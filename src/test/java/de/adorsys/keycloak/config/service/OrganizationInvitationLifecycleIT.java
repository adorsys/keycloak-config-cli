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
import de.adorsys.keycloak.config.AbstractImportIT;
import de.adorsys.keycloak.config.resource.OrganizationInvitationResource;
import de.adorsys.keycloak.config.util.VersionUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.representations.idm.RealmRepresentation;
import org.testcontainers.DockerClientFactory;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class OrganizationInvitationLifecycleIT extends AbstractImportIT {
    private static final String REALM = "organization-invitation-lifecycle";
    private static final String MAIL_HOST = "invitation-mail";

    @TempDir
    private Path directory;

    @Test
    @Timeout(120)
    void shouldSendOnceAndPreserveInvitationDuringFullImport() throws Exception {
        assumeTrue(VersionUtil.ge(KEYCLOAK_VERSION, "26.5"));
        try (var network = Network.newNetwork();
                var mail = new GenericContainer<>(DockerImageName.parse("axllent/mailpit:v1.27"))
                        .withNetwork(network)
                        .withNetworkAliases(MAIL_HOST)
                        .withExposedPorts(8025)
                        .waitingFor(Wait.forHttp("/api/v1/messages").forPort(8025))) {
            mail.start();
            var docker = DockerClientFactory.instance().client();
            String keycloakId = KEYCLOAK_CONTAINER.getContainerId();
            docker.connectToNetworkCmd().withContainerId(keycloakId).withNetworkId(network.getId()).exec();
            try {
                verifyLifecycle(mail);
            } finally {
                docker.disconnectFromNetworkCmd().withContainerId(keycloakId).withNetworkId(network.getId()).exec();
            }
        }
    }

    private void verifyLifecycle(GenericContainer<?> mail) throws Exception {
        var realm = new RealmRepresentation();
        realm.setRealm(REALM);
        realm.setEnabled(true);
        realm.setOrganizationsEnabled(true);
        realm.setSmtpServer(Map.of("host", MAIL_HOST, "port", "1025", "from", "keycloak@example.test"));
        keycloakProvider.getInstance().realms().create(realm);

        var fixture = Files.writeString(directory.resolve("initial.json"), """
                {"realm":"%s","organizations":[
                  {"name":"Invited organization","alias":"invited","enabled":true},
                  {"name":"Empty organization","alias":"empty","enabled":true},
                  {"name":"Retained organization","alias":"retained","enabled":true}]}
                """.formatted(REALM));
        var cleanup = Files.writeString(directory.resolve("cleanup.json"), """
                {"realm":"%s","organizations":[{"name":"Retained organization","alias":"retained","enabled":true}]}
                """.formatted(REALM));
        var batch = Files.writeString(directory.resolve("invitation.yaml"), """
                realm: %s
                organization: invited
                invitations:
                  - email: new-member@example.test
                """.formatted(REALM));

        verifySuccess(run("initial", "--import.files.locations=file:" + fixture), "initial");
        var resource = keycloakProvider.getCustomApiProxy(OrganizationInvitationResource.class);
        String organizationId = resource.searchOrganizations(REALM, null, false, 0, 100).stream()
                .filter(organization -> "invited".equals(organization.getAlias())).findFirst().orElseThrow().getId();
        String[] inviteArgs = {"--run.operation=ORGANIZATION_INVITATIONS", "--organization-invitations.file=" + batch};
        var firstSend = run("send-first", inviteArgs);
        var secondSend = run("send-second", inviteArgs);
        try {
            verifySuccess(firstSend, "send-first");
            verifySuccess(secondSend, "send-second");
        } finally {
            firstSend.destroyForcibly();
            secondSend.destroyForcibly();
        }
        var invitations = resource.searchInvitations(REALM, organizationId, null, 0, 10);
        assertEquals(1, invitations.size());

        verifySuccess(run("cleanup", "--import.files.locations=file:" + cleanup), "cleanup");
        assertEquals(List.of("invited", "retained"), resource.searchOrganizations(REALM, null, false, 0, 100)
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

    private Process run(String job, String... arguments) throws IOException {
        List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", "target/keycloak-config-cli.jar", "--keycloak.url=" + System.getProperty("keycloak.url"),
                "--keycloak.user=" + System.getProperty("keycloak.user"),
                "--keycloak.password=" + System.getProperty("keycloak.password"),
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

    private Path log(String job) {
        return directory.resolve(job + ".log");
    }
}
