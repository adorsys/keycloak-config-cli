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
import de.adorsys.keycloak.config.util.VersionUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.ClientScopeRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

/**
 * Runs the packaged JAR with a service account of the imported realm that has only the roles it needs. The admin
 * account of the tests only prepares and reads the realms. Documented in docs/AUTHENTICATION.md.
 */
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class RealmServiceAccountPermissionsIT extends AbstractImportIT {
    private static final String REALM_NAME = "service-account-permissions";
    private static final String OTHER_REALM_NAME = "service-account-permissions-other";
    private static final String CLIENT = "limited-config-cli";
    private static final String WRITE_ROLE = "manage-realm";
    private static final boolean REQUIRES_ADMIN_API_SCOPE = VersionUtil.ge(KEYCLOAK_VERSION, "26.8.2");

    @TempDir
    Path directory;

    private final String secret = UUID.randomUUID().toString();

    @BeforeEach
    void createRealms() {
        ClientRepresentation client = new ClientRepresentation();
        client.setClientId(CLIENT);
        client.setSecret(secret);
        client.setServiceAccountsEnabled(true);
        client.setStandardFlowEnabled(false);

        RealmRepresentation realm = new RealmRepresentation();
        realm.setRealm(REALM_NAME);
        realm.setEnabled(true);
        realm.setDisplayName("Before");
        realm.setClients(List.of(client));
        keycloakProvider.getInstance().realms().create(realm);

        RealmRepresentation other = new RealmRepresentation();
        other.setRealm(OTHER_REALM_NAME);
        other.setEnabled(true);
        other.setDisplayName("Before");
        keycloakProvider.getInstance().realms().create(other);
    }

    @AfterEach
    void removeRealms() {
        realm(REALM_NAME).remove();
        realm(OTHER_REALM_NAME).remove();
    }

    @Test
    void shouldUpdateTheRealmWithTheWriteRoleOnly() throws Exception {
        grant(WRITE_ROLE);
        allowAdminApi();

        ImportRun run = importDisplayName(REALM_NAME);

        assertThat(run.output(), run.exitCode(), is(0));
        assertDisplayNames("After", "Before");
    }

    @Test
    void shouldFailWithForbiddenWithoutTheWriteRole() throws Exception {
        grant("view-realm");
        allowAdminApi();

        ImportRun run = importDisplayName(REALM_NAME);

        assertThat(run.output(), run.exitCode(), is(1));
        assertThat(run.output(), containsString("Cannot update realm '" + REALM_NAME + "'"));
        assertThat(run.output(), containsString("HTTP 403 Forbidden"));
        assertDisplayNames("Before", "Before");
    }

    @Test
    void shouldNameTheStepThatNeedsAnotherRole() throws Exception {
        grant(WRITE_ROLE);
        allowAdminApi();

        ImportRun run = runImport("""
                {
                  "realm": "%s",
                  "identityProviders": [{"alias": "example", "providerId": "oidc", "config": {"clientId": "example"}}]
                }
                """.formatted(REALM_NAME));

        assertThat(run.output(), run.exitCode(), is(1));
        assertThat(run.output(), containsString("refused access while importing identity-providers of realm '" + REALM_NAME + "'"));
        assertThat(run.output(), containsString("HTTP 403 Forbidden"));
        assertThat(realm(REALM_NAME).identityProviders().findAll().size(), is(0));
    }

    @Test
    void shouldFailWithForbiddenForAnotherRealm() throws Exception {
        grant(WRITE_ROLE);
        allowAdminApi();

        ImportRun run = importDisplayName(OTHER_REALM_NAME);

        assertThat(run.output(), run.exitCode(), is(1));
        assertThat(run.output(), containsString("HTTP 403 Forbidden"));
        assertDisplayNames("Before", "Before");
    }

    /** Keycloak 26.8.2+ refuses the token itself. Older versions do not check its audience and have no such scope. */
    @Test
    void shouldFailWithUnauthorizedWithoutTheAdminApiScope() throws Exception {
        grant(WRITE_ROLE);

        ImportRun run = importDisplayName(REALM_NAME);

        if (REQUIRES_ADMIN_API_SCOPE) {
            assertThat(run.output(), run.exitCode(), is(1));
            assertThat(run.output(), containsString("HTTP 401 Unauthorized"));
            assertThat(run.output(), not(containsString("HTTP 403 Forbidden")));
            assertDisplayNames("Before", "Before");
        } else {
            assertThat(run.output(), run.exitCode(), is(0));
            assertDisplayNames("After", "Before");
        }
    }

    private void assertDisplayNames(String expected, String expectedOther) {
        assertThat(realm(REALM_NAME).toRepresentation().getDisplayName(), is(expected));
        assertThat("other realm", realm(OTHER_REALM_NAME).toRepresentation().getDisplayName(), is(expectedOther));
    }

    private void grant(String roleName) {
        RealmResource realm = realm(REALM_NAME);
        String realmManagementId = clientId("realm-management");
        RoleRepresentation role = realm.clients().get(realmManagementId).roles().get(roleName).toRepresentation();
        String serviceAccountId = realm.clients().get(clientId(CLIENT)).getServiceAccountUser().getId();
        realm.users().get(serviceAccountId).roles().clientLevel(realmManagementId).add(List.of(role));
    }

    private void allowAdminApi() {
        if (!REQUIRES_ADMIN_API_SCOPE) {
            return;
        }
        String scopeId = realm(REALM_NAME).clientScopes().findAll().stream()
                .filter(scope -> "kc-admin-api".equals(scope.getName()))
                .map(ClientScopeRepresentation::getId)
                .findFirst().orElseThrow();
        realm(REALM_NAME).clients().get(clientId(CLIENT)).addDefaultClientScope(scopeId);
    }

    private String clientId(String name) {
        return realm(REALM_NAME).clients().findByClientId(name).get(0).getId();
    }

    private RealmResource realm(String name) {
        return keycloakProvider.getInstance().realm(name);
    }

    private ImportRun importDisplayName(String realm) throws IOException, InterruptedException {
        return runImport("""
                {"realm": "%s", "displayName": "After"}
                """.formatted(realm));
    }

    private ImportRun runImport(String content) throws IOException, InterruptedException {
        Path file = Files.writeString(directory.resolve("realm.json"), content);
        Path output = directory.resolve("output.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--import.files.locations=" + file,
                "--keycloak.login-realm=" + REALM_NAME,
                "--keycloak.grant-type=client_credentials",
                "--keycloak.client-id=" + CLIENT,
                "--keycloak.skip-server-info=true",
                "--keycloak.version=" + KEYCLOAK_VERSION);
        builder.environment().putAll(Map.of(
                "KEYCLOAK_URL", System.getProperty("keycloak.url"),
                "KEYCLOAK_CLIENTSECRET", secret));

        Process process = builder.redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertThat("import finished in time", process.waitFor(60, TimeUnit.SECONDS), is(true));
        } finally {
            process.destroyForcibly();
        }
        String text = Files.readString(output);
        // no assertion on the text itself, its message would show the secret
        assertThat("the output contains the client secret", text.contains(secret), is(false));
        return new ImportRun(process.exitValue(), text);
    }

    private record ImportRun(int exitCode, String output) {
    }
}
