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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.UserRepresentation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;

/**
 * Runs the packaged JAR with generated credentials and the default log levels, and looks for them in its output.
 *
 * <p>A failure only names the scenario and the credential. Never add the output to an assertion message: it would end up
 * in the test reports.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class CliOutputRedactionIT extends AbstractImportIT {
    private static final String REALM_NAME = "output-redaction";
    private static final String ADMIN = "output-redaction-admin";
    private static final Pattern TOKEN = Pattern.compile("Bearer\\s+[\\w.-]+|eyJ[\\w-]{10,}\\.[\\w-]+");

    @TempDir
    Path directory;

    private final String loginPassword = "login-" + UUID.randomUUID();
    private final String clientSecret = "client-" + UUID.randomUUID();
    private final String substitutedPassword = "substituted-" + UUID.randomUUID();

    @BeforeEach
    void createAdminWithGeneratedPassword() {
        CredentialRepresentation password = new CredentialRepresentation();
        password.setType(CredentialRepresentation.PASSWORD);
        password.setValue(loginPassword);
        password.setTemporary(false);

        UserRepresentation user = new UserRepresentation();
        user.setUsername(ADMIN);
        user.setEmail(ADMIN + "@example.com");
        user.setFirstName("Output");
        user.setLastName("Redaction");
        user.setEnabled(true);
        user.setCredentials(List.of(password));

        RealmResource master = keycloakProvider.getInstance().realm("master");
        master.users().create(user).close();
        master.users().get(adminId()).roles().realmLevel().add(List.of(master.roles().get("admin").toRepresentation()));
    }

    @AfterEach
    void cleanUp() {
        if (realmExists()) {
            keycloakProvider.getInstance().realm(REALM_NAME).remove();
        }
        keycloakProvider.getInstance().realm("master").users().get(adminId()).remove();
    }

    @ParameterizedTest
    @ValueSource(strings = {"default", "json-log"})
    void shouldNotPrintCredentials(String profile) throws Exception {
        CliRun failedLogin = runCli(profile, "wrong-" + loginPassword, realmFile("https://app.example.com"));
        assertPath(profile + ", failed login", failedLogin, 1, "Error during Keycloak import: HTTP 40[01] ");
        assertThat(profile + ", failed login: realm exists", realmExists(), is(false));
        assertNoCredentials(profile + ", failed login", failedLogin);

        CliRun dryRun = runCli(profile, loginPassword, realmFile("https://app.example.com"), "--dry-run");
        assertPath(profile + ", dry run", dryRun, 0, "realm '" + REALM_NAME + "': \\+ CREATE ");
        assertThat(profile + ", dry run: realm exists", realmExists(), is(false));
        assertNoCredentials(profile + ", dry run", dryRun);

        CliRun rejected = runCli(profile, loginPassword, realmFile("not a url"));
        assertPath(profile + ", rejected import", rejected, 1, "Cannot create client 'redaction-client'");
        assertNoCredentials(profile + ", rejected import", rejected);

        CliRun imported = runCli(profile, loginPassword, realmFile("https://app.example.com"));
        assertPath(profile + ", import", imported, 0, "keycloak-config-cli ran in ");
        RealmResource realm = keycloakProvider.getInstance().realm(REALM_NAME);
        String clientId = realm.clients().findByClientId("redaction-client").get(0).getId();
        assertThat(profile + ", import: client secret was imported",
                clientSecret.equals(realm.clients().get(clientId).getSecret().getValue()), is(true));
        assertNoCredentials(profile + ", import", imported);
    }

    /** Without this, a detector that finds nothing at all would pass the test above. */
    @Test
    void shouldDetectEveryCredential() {
        String output = """
                password=%s
                {"message": "secret %s and %s"}
                Authorization: Bearer abc.def
                {"smtpServer": {}}
                """.formatted(loginPassword, clientSecret, substitutedPassword);

        assertThat(findCredentials(output),
                is(Set.of("login password", "client secret", "substituted password", "access token", "request body")));
        assertThat(findCredentials("Dry-run plan: 1 to create"), is(empty()));
    }

    private Set<String> findCredentials(String output) {
        Set<String> found = new TreeSet<>();
        Map.of(
                "login password", loginPassword,
                "client secret", clientSecret,
                "substituted password", substitutedPassword,
                // a field of the realm that the CLI sends to Keycloak, but has no reason to mention
                "request body", "smtpServer"
        ).forEach((name, value) -> {
            if (output.contains(value)) {
                found.add(name);
            }
        });
        if (TOKEN.matcher(output).find()) {
            found.add("access token");
        }
        return found;
    }

    private void assertNoCredentials(String scenario, CliRun run) {
        assertThat(scenario + ": credentials in the output", findCredentials(run.output()), is(empty()));
    }

    private static void assertPath(String scenario, CliRun run, int exitCode, String expectedOutput) {
        assertThat(scenario + ": exit code", run.exitCode(), is(exitCode));
        assertThat(scenario + ": output has the expected message", Pattern.compile(expectedOutput).matcher(run.output()).find(), is(true));
    }

    /** The password of the mail server comes from an environment variable. */
    private String realmFile(String rootUrl) {
        return """
                {
                  "enabled": true,
                  "realm": "%s",
                  "smtpServer": {
                    "host": "mail.example.com", "from": "keycloak@example.com",
                    "auth": "true", "user": "keycloak", "password": "$(env:REDACTION_MAIL_PASSWORD)"
                  },
                  "clients": [{"clientId": "redaction-client", "secret": "%s", "rootUrl": "%s"}]
                }
                """.formatted(REALM_NAME, clientSecret, rootUrl);
    }

    private CliRun runCli(String profile, String password, String content, String... options) throws IOException, InterruptedException {
        Path file = Files.writeString(directory.resolve("realm.json"), content);
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--import.files.locations=" + file,
                "--import.var-substitution.enabled=true");
        builder.command().addAll(List.of(options));
        builder.environment().putAll(Map.of(
                "SPRING_PROFILES_ACTIVE", profile,
                "REDACTION_MAIL_PASSWORD", substitutedPassword,
                "KEYCLOAK_URL", System.getProperty("keycloak.url"),
                "KEYCLOAK_USER", ADMIN,
                "KEYCLOAK_PASSWORD", password));

        // both streams, kept in memory
        Process process = builder.redirectErrorStream(true).start();
        try {
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertThat("CLI finished in time", process.waitFor(60, TimeUnit.SECONDS), is(true));
            return new CliRun(process.exitValue(), output);
        } finally {
            process.destroyForcibly();
        }
    }

    private String adminId() {
        return keycloakProvider.getInstance().realm("master").users().search(ADMIN, true).get(0).getId();
    }

    private boolean realmExists() {
        return keycloakProvider.getInstance().realms().findAll().stream()
                .map(RealmRepresentation::getRealm).anyMatch(REALM_NAME::equals);
    }

    /** Not a record: its toString() would print the output. */
    private static final class CliRun {
        private final int exitCode;
        private final String output;

        CliRun(int exitCode, String output) {
            this.exitCode = exitCode;
            this.output = output;
        }

        int exitCode() {
            return exitCode;
        }

        String output() {
            return output;
        }
    }
}
