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

import com.fasterxml.jackson.databind.json.JsonMapper;
import de.adorsys.keycloak.config.resource.OrganizationInvitationResource;
import de.adorsys.keycloak.config.util.VersionUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.KeycloakBuilder;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class OrganizationInvitationLifecycleIT {
    private static final String REALM = "organization-invitation-lifecycle";
    private static final String MAIL_HOST = "invitation-mail";
    private static final String ADMIN_USER = "admin";
    private static final String ADMIN_PASSWORD = "admin123";

    @TempDir
    private Path directory;

    @Test
    @Timeout(210)
    void shouldSendOnceAndPreserveInvitationDuringFullImport() throws Exception {
        String version = System.getProperty("keycloak.version");
        assumeTrue(VersionUtil.ge(version, "26.5"));
        String image = System.getProperty("keycloak.dockerImage", "quay.io/keycloak/keycloak");
        String tagSuffix = System.getProperty("keycloak.dockerTagSuffix", "");

        try (var network = Network.newNetwork();
                var mail = new GenericContainer<>(DockerImageName.parse("axllent/mailpit:v1.27"))
                        .withNetwork(network)
                        .withNetworkAliases(MAIL_HOST)
                        .withExposedPorts(8025)
                        .waitingFor(Wait.forHttp("/api/v1/messages").forPort(8025));
                var server = new GenericContainer<>(DockerImageName.parse(image + ":" + version + tagSuffix))
                        .withNetwork(network)
                        .withExposedPorts(8080)
                        .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", ADMIN_USER)
                        .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", ADMIN_PASSWORD)
                        .withCommand("start-dev")
                        .waitingFor(Wait.forHttp("/").forPort(8080))
                        .withStartupTimeout(Duration.ofSeconds(150))) {
            mail.start();
            server.start();
            var baseUrl = URI.create("http://" + server.getHost() + ":" + server.getMappedPort(8080));
            try (var keycloak = KeycloakBuilder.builder().serverUrl(baseUrl.toString()).realm("master")
                    .clientId("admin-cli").username(ADMIN_USER).password(ADMIN_PASSWORD).build()) {
                verifyLifecycle(mail, baseUrl, keycloak.proxy(OrganizationInvitationResource.class, baseUrl));
            }
        }
    }

    private void verifyLifecycle(GenericContainer<?> mail, URI baseUrl, OrganizationInvitationResource resource)
            throws Exception {
        var fixture = Files.writeString(directory.resolve("initial.json"), """
                {"realm":"%s","enabled":true,"organizationsEnabled":true,
                "smtpServer":{"host":"%s","port":"1025","from":"keycloak@example.test"},
                "organizations":[
                  {"name":"Invited organization","alias":"invited","enabled":true},
                  {"name":"Empty organization","alias":"empty","enabled":true},
                  {"name":"Retained organization","alias":"retained","enabled":true}]}
                """.formatted(REALM, MAIL_HOST));
        var cleanup = Files.writeString(directory.resolve("cleanup.json"), """
                {"realm":"%s","organizations":[{"name":"Retained organization","alias":"retained","enabled":true}]}
                """.formatted(REALM));
        var batch = Files.writeString(directory.resolve("invitation.yaml"), """
                realm: %s
                organization: invited
                invitations:
                  - email: new-member@example.test
                """.formatted(REALM));

        verifySuccess(run(baseUrl, "initial", "--import.files.locations=file:" + fixture), "initial");
        String organizationId = resource.searchOrganizations(REALM, null, false, 0, 100).stream()
                .filter(organization -> "invited".equals(organization.getAlias())).findFirst().orElseThrow().getId();
        String[] inviteArgs = {"--run.operation=ORGANIZATION_INVITATIONS", "--organization-invitations.file=" + batch};
        var firstSend = run(baseUrl, "send-first", inviteArgs);
        var secondSend = run(baseUrl, "send-second", inviteArgs);
        try {
            verifySuccess(firstSend, "send-first");
            verifySuccess(secondSend, "send-second");
        } finally {
            firstSend.destroyForcibly();
            secondSend.destroyForcibly();
        }
        var invitations = resource.searchInvitations(REALM, organizationId, null, 0, 10);
        assertEquals(1, invitations.size());

        verifyFailure(run(baseUrl, "cleanup", "--import.files.locations=file:" + cleanup), "cleanup",
                "Cannot delete organizations [invited]");
        assertEquals(List.of("empty", "invited", "retained"), resource.searchOrganizations(REALM, null, false, 0, 100)
                .stream().map(organization -> organization.getAlias()).sorted().toList());
        assertEquals(List.of(invitations.get(0).getId()),
                resource.searchInvitations(REALM, organizationId, null, 0, 10).stream()
                        .map(invitation -> invitation.getId()).toList());
        var mailbox = URI.create("http://" + mail.getHost() + ":" + mail.getMappedPort(8025) + "/api/v1/messages");
        var request = HttpRequest.newBuilder(mailbox).GET().build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertEquals(1, JsonMapper.builder().build().readTree(response.body()).path("total").asInt());
    }

    private Process run(URI baseUrl, String job, String... arguments) throws IOException {
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xmx384m", "-jar", "target/keycloak-config-cli.jar", "--keycloak.url=" + baseUrl,
                "--keycloak.user=" + ADMIN_USER, "--keycloak.password=" + ADMIN_PASSWORD,
                "--import.files.include-hidden-files=true",
                "--organization-lock.directory=" + directory.resolve("locks")));
        command.addAll(List.of(arguments));
        return new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log(job).toFile()).start();
    }

    private void verifySuccess(Process process, String job) throws Exception {
        try {
            assertTrue(process.waitFor(35, TimeUnit.SECONDS), () -> "CLI did not finish. See " + log(job));
            assertEquals(0, process.exitValue(), Files.readString(log(job)));
        } finally {
            process.destroyForcibly();
        }
    }

    private void verifyFailure(Process process, String job, String expectedError) throws Exception {
        try {
            assertTrue(process.waitFor(35, TimeUnit.SECONDS), () -> "CLI did not finish. See " + log(job));
            String output = Files.readString(log(job));
            assertNotEquals(0, process.exitValue(), output);
            assertTrue(output.contains(expectedError), output);
        } finally {
            process.destroyForcibly();
        }
    }

    private Path log(String job) {
        return directory.resolve(job + ".log");
    }
}
