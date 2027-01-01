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

import de.adorsys.keycloak.config.AbstractImportIT;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.ProtocolMapperRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

/**
 * Imports the same realm several times without the checksum cache, so that every run updates the existing resources.
 * Every import runs the packaged JAR in its own process.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class RepeatedRealmImportIT extends AbstractImportIT {
    private static final String REALM_NAME = "repeated-import";
    private static final String CLIENT = "repeated-client";
    private static final String GROUP = "repeated-group";
    private static final String ROLE = "repeated-role";
    private static final String FIRST_URI = "https://first.example.com/*";
    private static final String SECOND_URI = "https://second.example.com/*";

    @TempDir
    Path directory;

    @AfterEach
    void removeRealm() {
        if (keycloakProvider.getInstance().realms().findAll().stream().anyMatch(realm -> REALM_NAME.equals(realm.getRealm()))) {
            realm().remove();
        }
    }

    @Test
    void shouldKeepTheSameResources() throws Exception {
        runImport("first run", FIRST_URI);
        Map<String, Object> first = readRealm("first run");
        assertRequestedValues("first run", first, FIRST_URI);

        runImport("second run", FIRST_URI);
        assertSame("second run", readRealm("second run"), first);

        runImport("run with another redirect URI", SECOND_URI);
        Map<String, Object> expected = new TreeMap<>(first);
        expected.put("client.redirectUris", Set.of(SECOND_URI));
        assertSame("run with another redirect URI", readRealm("run with another redirect URI"), expected);
    }

    private static void assertRequestedValues(String run, Map<String, Object> actual, String redirectUri) {
        Map<String, Object> requested = Map.of(
                "realm.displayName", "Repeated import",
                "realm.accessTokenLifespan", 420,
                "client.publicClient", true,
                "client.redirectUris", Set.of(redirectUri),
                "group.attributes", Map.of("team", List.of("platform")),
                "group.realmRoles", Set.of(ROLE));
        requested.forEach((field, value) -> assertThat(run + ": " + field, actual.get(field), is(value)));
    }

    private static void assertSame(String run, Map<String, Object> actual, Map<String, Object> expected) {
        expected.forEach((field, value) -> assertThat(run + ": " + field, actual.get(field), is(value)));
    }

    /** The fields of the imported resources, including their IDs. Sets are used where Keycloak does not keep an order. */
    private Map<String, Object> readRealm(String run) {
        RealmRepresentation realm = realm().toRepresentation();

        List<ClientRepresentation> clients = realm().clients().findAll().stream()
                .filter(client -> CLIENT.equals(client.getClientId())).toList();
        assertThat(run + ": number of clients", clients, hasSize(1));
        ClientRepresentation client = clients.get(0);

        List<GroupRepresentation> groups = realm().groups().groups().stream()
                .filter(group -> GROUP.equals(group.getName())).toList();
        assertThat(run + ": number of groups", groups, hasSize(1));
        GroupRepresentation group = realm().groups().group(groups.get(0).getId()).toRepresentation();

        List<RoleRepresentation> roles = realm().roles().list().stream()
                .filter(role -> ROLE.equals(role.getName())).toList();
        assertThat(run + ": number of roles", roles, hasSize(1));

        Map<String, Object> fields = new TreeMap<>();
        fields.put("realm.id", realm.getId());
        fields.put("realm.displayName", realm.getDisplayName());
        fields.put("realm.accessTokenLifespan", realm.getAccessTokenLifespan());
        fields.put("client.id", client.getId());
        fields.put("client.enabled", client.isEnabled());
        fields.put("client.publicClient", client.isPublicClient());
        fields.put("client.standardFlowEnabled", client.isStandardFlowEnabled());
        fields.put("client.directAccessGrantsEnabled", client.isDirectAccessGrantsEnabled());
        fields.put("client.redirectUris", Set.copyOf(client.getRedirectUris()));
        fields.put("client.webOrigins", Set.copyOf(client.getWebOrigins()));
        fields.put("client.defaultClientScopes", Set.copyOf(client.getDefaultClientScopes()));
        fields.put("client.optionalClientScopes", Set.copyOf(client.getOptionalClientScopes()));
        fields.put("client.protocolMappers", client.getProtocolMappers().stream()
                .collect(Collectors.toMap(ProtocolMapperRepresentation::getId, ProtocolMapperRepresentation::getName)));
        fields.put("role.id", roles.get(0).getId());
        fields.put("group.id", group.getId());
        fields.put("group.path", group.getPath());
        fields.put("group.attributes", group.getAttributes());
        fields.put("group.realmRoles", Set.copyOf(group.getRealmRoles()));
        return fields;
    }

    private void runImport(String run, String redirectUri) throws IOException, InterruptedException {
        Path file = Files.writeString(directory.resolve("realm.json"), """
                {
                  "enabled": true,
                  "realm": "%s",
                  "displayName": "Repeated import",
                  "accessTokenLifespan": 420,
                  "clients": [
                    {
                      "clientId": "%s",
                      "publicClient": true,
                      "redirectUris": ["%s"],
                      "webOrigins": ["https://app.example.com"],
                      "protocolMappers": [
                        {
                          "name": "username",
                          "protocol": "openid-connect",
                          "protocolMapper": "oidc-usermodel-property-mapper",
                          "config": {"user.attribute": "username", "claim.name": "login", "access.token.claim": "true"}
                        }
                      ]
                    }
                  ],
                  "roles": {"realm": [{"name": "%s"}]},
                  "groups": [{"name": "%s", "attributes": {"team": ["platform"]}, "realmRoles": ["%s"]}]
                }
                """.formatted(REALM_NAME, CLIENT, redirectUri, ROLE, GROUP, ROLE));

        Path output = directory.resolve("output.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--import.files.locations=" + file,
                "--import.cache.enabled=false");
        builder.environment().putAll(Map.of(
                "KEYCLOAK_URL", System.getProperty("keycloak.url"),
                "KEYCLOAK_USER", System.getProperty("keycloak.user"),
                "KEYCLOAK_PASSWORD", System.getProperty("keycloak.password")));

        Process process = builder.redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertThat(run + ": finished in time", process.waitFor(60, TimeUnit.SECONDS), is(true));
        } finally {
            process.destroyForcibly();
        }
        assertThat(run + ": exit code, output:\n" + Files.readString(output), process.exitValue(), is(0));
    }

    private RealmResource realm() {
        return keycloakProvider.getInstance().realm(REALM_NAME);
    }
}
