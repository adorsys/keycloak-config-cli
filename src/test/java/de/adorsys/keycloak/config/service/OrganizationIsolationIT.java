/*-
 * ---license-start
 * keycloak-config-cli
 * ---
 * Copyright (C) 2017 - 2026 adorsys GmbH & Co. KG @ https://adorsys.com
 * ---
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * ---license-end
 */

package de.adorsys.keycloak.config.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.adorsys.keycloak.config.util.VersionUtil;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.stream.StreamSupport;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Two organizations and the realm each have a group {@code engineering}, and one organization has a pending invitation.
 * Mail goes to a local mail catcher. Every run starts the packaged JAR in its own process.
 */
@Timeout(value = 300, unit = TimeUnit.SECONDS)
class OrganizationIsolationIT {
    private static final String KEYCLOAK_VERSION = System.getProperty("keycloak.version");
    private static final String MAIL_HOST = "isolation-mail";
    private static final String ADMIN_USER = "admin";
    private static final String ADMIN_PASSWORD = "admin123";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();

    private static Network network;
    private static GenericContainer<?> mail;
    private static GenericContainer<?> keycloak;

    @TempDir
    Path directory;

    /** Not in {@code @BeforeAll}, so that the reports name the tests that older Keycloak versions skip. */
    @BeforeEach
    void startKeycloakAndMailCatcher() {
        assumeTrue(VersionUtil.ge(KEYCLOAK_VERSION, "26.6"), "organization groups require Keycloak 26.6+");
        if (keycloak != null) {
            return;
        }

        network = Network.newNetwork();
        mail = new GenericContainer<>(DockerImageName.parse("axllent/mailpit:v1.27"))
                .withNetwork(network)
                .withNetworkAliases(MAIL_HOST)
                .withExposedPorts(8025)
                .waitingFor(Wait.forHttp("/api/v1/messages").forPort(8025));
        mail.start();

        String image = System.getProperty("keycloak.dockerImage", "quay.io/keycloak/keycloak");
        String tagSuffix = System.getProperty("keycloak.dockerTagSuffix", "");
        keycloak = new GenericContainer<>(DockerImageName.parse(image + ":" + KEYCLOAK_VERSION + tagSuffix))
                .withNetwork(network)
                .withExposedPorts(8080)
                .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", ADMIN_USER)
                .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", ADMIN_PASSWORD)
                .withCommand("start-dev")
                .waitingFor(Wait.forHttp("/").forPort(8080))
                .withStartupTimeout(Duration.ofSeconds(150));
        keycloak.start();
    }

    @AfterAll
    static void stopContainers() {
        if (keycloak != null) {
            keycloak.stop();
        }
        if (mail != null) {
            mail.stop();
        }
        if (network != null) {
            network.close();
        }
    }

    @Test
    void shouldOnlyChangeTheGroupOfOneOrganization() throws Exception {
        String realm = "organization-isolation";
        createRealmWithInvitation(realm);
        Group first = organizationGroup(realm, "first");
        Group second = organizationGroup(realm, "second");
        Group ofRealm = realmGroup(realm);
        assertThat(first.members(), is(Set.of("alice")));
        assertThat(second.members(), is(Set.of("bob")));
        assertThat(ofRealm.members(), is(Set.of("carol")));
        assertThat("groups with their own ID", Set.copyOf(List.of(first.id(), second.id(), ofRealm.id())).size(), is(3));
        JsonNode invitations = invitations(realm, "second");
        int mails = mailCount();

        // the repeated import runs without the cache, otherwise the CLI would skip the realm
        for (String step : List.of("update", "repeat")) {
            assertSuccess(runCli(importFile(realm, "[\"alice\", \"dave\"]", true), "--import.cache.enabled=false"));

            assertThat(step + ": group of the first organization", organizationGroup(realm, "first"),
                    is(new Group(first.id(), first.path(), Set.of("alice", "dave"))));
            assertThat(step + ": group of the second organization", organizationGroup(realm, "second"), is(second));
            assertThat(step + ": group of the realm", realmGroup(realm), is(ofRealm));
            assertThat(step + ": invitations", invitations(realm, "second"), is(invitations));
            assertThat(step + ": number of mails", mailCount(), is(mails));
        }
    }

    @Test
    void shouldRefuseToDeleteAnOrganizationWithAPendingInvitation() throws Exception {
        String realm = "organization-isolation-delete";
        createRealmWithInvitation(realm);
        String organizationId = organizationId(realm, "second");
        Group second = organizationGroup(realm, "second");
        JsonNode invitations = invitations(realm, "second");
        int mails = mailCount();

        CliRun run = runCli(importFile(realm, "[\"alice\"]", false), "--import.managed.organization=full");

        assertThat(run.output(), run.exitCode(), is(1));
        assertThat(run.output(), containsString("Cannot delete organizations [second]"));
        assertThat(organizationId(realm, "second"), is(organizationId));
        assertThat(organizationGroup(realm, "second"), is(second));
        assertThat(invitations(realm, "second"), is(invitations));
        assertThat(mailCount(), is(mails));
    }

    private void createRealmWithInvitation(String realm) throws Exception {
        assertSuccess(runCli(importFile(realm, "[\"alice\"]", true)));

        Path invitation = Files.writeString(directory.resolve("invitation.yaml"), """
                realm: %s
                organization: second
                invitations:
                  - email: new-member@example.test
                """.formatted(realm));
        int mails = mailCount();
        assertSuccess(runCli(null, "--run.operation=ORGANIZATION_INVITATIONS", "--organization-invitations.file=" + invitation));
        assertThat("pending invitations", invitations(realm, "second").size(), is(1));
        assertThat("mails for the invitation", mailCount() - mails, is(1));
    }

    private Path importFile(String realm, String firstGroupMembers, boolean withSecondOrganization) throws IOException {
        String second = """
                , {
                  "name": "Second", "alias": "second", "enabled": true,
                  "members": [{"username": "bob"}],
                  "groups": [{"name": "engineering", "members": ["bob"]}]
                }
                """;
        return Files.writeString(directory.resolve("realm.json"), """
                {
                  "enabled": true,
                  "realm": "%s",
                  "organizationsEnabled": true,
                  "smtpServer": {"host": "%s", "port": "1025", "from": "keycloak@example.test"},
                  "groups": [{"name": "engineering"}],
                  "users": [
                    {"username": "alice", "email": "alice@example.test", "enabled": true},
                    {"username": "bob", "email": "bob@example.test", "enabled": true},
                    {"username": "carol", "email": "carol@example.test", "enabled": true, "groups": ["/engineering"]},
                    {"username": "dave", "email": "dave@example.test", "enabled": true}
                  ],
                  "organizations": [
                    {
                      "name": "First", "alias": "first", "enabled": true,
                      "members": [{"username": "alice"}, {"username": "dave"}],
                      "groups": [{"name": "engineering", "members": %s}]
                    }%s
                  ]
                }
                """.formatted(realm, MAIL_HOST, firstGroupMembers, withSecondOrganization ? second : ""));
    }

    private static void assertSuccess(CliRun run) {
        assertThat(run.output(), run.exitCode(), is(0));
    }

    private CliRun runCli(Path importFile, String... options) throws IOException, InterruptedException {
        Path output = directory.resolve("output.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--organization-lock.directory=" + directory.resolve("locks"));
        if (importFile != null) {
            builder.command().add("--import.files.locations=" + importFile);
        }
        builder.command().addAll(List.of(options));
        builder.environment().putAll(Map.of(
                "KEYCLOAK_URL", keycloakUrl(),
                "KEYCLOAK_USER", ADMIN_USER,
                "KEYCLOAK_PASSWORD", ADMIN_PASSWORD));

        Process process = builder.redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertThat("CLI finished in time", process.waitFor(60, TimeUnit.SECONDS), is(true));
        } finally {
            process.destroyForcibly();
        }
        return new CliRun(process.exitValue(), Files.readString(output));
    }

    private static Group organizationGroup(String realm, String alias) throws IOException, InterruptedException {
        return onlyGroup(realm, "/organizations/" + organizationId(realm, alias) + "/groups");
    }

    private static Group realmGroup(String realm) throws IOException, InterruptedException {
        return onlyGroup(realm, "/groups");
    }

    private static Group onlyGroup(String realm, String groupsPath) throws IOException, InterruptedException {
        JsonNode groups = admin(realm, groupsPath);
        assertThat(groupsPath + ": number of groups", groups.size(), is(1));
        JsonNode group = groups.get(0);
        assertThat(groupsPath, group.path("name").asText(), is("engineering"));

        String id = group.path("id").asText();
        Set<String> members = new TreeSet<>();
        admin(realm, groupsPath + "/" + id + "/members").forEach(member -> members.add(member.path("username").asText()));
        return new Group(id, group.path("path").asText(), members);
    }

    private static String organizationId(String realm, String alias) throws IOException, InterruptedException {
        return StreamSupport.stream(admin(realm, "/organizations?briefRepresentation=false").spliterator(), false)
                .filter(organization -> alias.equals(organization.path("alias").asText()))
                .map(organization -> organization.path("id").asText())
                .findFirst().orElseThrow();
    }

    /** With the ID, status and dates. */
    private static JsonNode invitations(String realm, String alias) throws IOException, InterruptedException {
        return admin(realm, "/organizations/" + organizationId(realm, alias) + "/invitations");
    }

    private static int mailCount() throws IOException, InterruptedException {
        URI mailbox = URI.create("http://" + mail.getHost() + ":" + mail.getMappedPort(8025) + "/api/v1/messages");
        return send(HttpRequest.newBuilder(mailbox).build()).path("total").asInt();
    }

    private static JsonNode admin(String realm, String path) throws IOException, InterruptedException {
        HttpRequest login = HttpRequest.newBuilder(URI.create(keycloakUrl() + "/realms/master/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "grant_type=password&client_id=admin-cli&username=" + ADMIN_USER + "&password=" + ADMIN_PASSWORD))
                .build();
        return send(HttpRequest.newBuilder(URI.create(keycloakUrl() + "/admin/realms/" + realm + path))
                .header("Authorization", "Bearer " + send(login).path("access_token").asText())
                .build());
    }

    private static JsonNode send(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(request.uri().getPath(), response.statusCode(), is(200));
        return JSON.readTree(response.body());
    }

    private static String keycloakUrl() {
        return "http://" + keycloak.getHost() + ":" + keycloak.getMappedPort(8080);
    }

    private record Group(String id, String path, Set<String> members) {
    }

    private record CliRun(int exitCode, String output) {
    }
}
