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

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.adorsys.keycloak.config.AbstractImportIT;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

/**
 * Imports the same configuration as JSON and as YAML. Every import runs the packaged JAR in its own process with the
 * variables it needs. Documented in docs/IMPORT.md and docs/VARIABLE_SUBSTITUTION.md.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class ImportInputParityIT extends AbstractImportIT {
    private static final String REALM_PREFIX = "input-parity-";
    private static final String CLIENT = "parity-client";
    private static final String SUBSTITUTION = "--import.var-substitution.enabled=true";
    private static final String REDIRECT_URI = "https://app.example.com/callback?from=login&lang=nl";
    private static final String NOTICE = "First \"quoted\" line\n  it's indented: {not json}\n\nZoë paid 5 € # no comment\n";

    @TempDir
    Path directory;

    @AfterEach
    void removeRealms() {
        keycloakProvider.getInstance().realms().findAll().stream()
                .map(RealmRepresentation::getRealm)
                .filter(name -> name.startsWith(REALM_PREFIX))
                .forEach(name -> keycloakProvider.getInstance().realm(name).remove());
    }

    @Test
    void shouldResolveTheSameValues() throws Exception {
        // variables are replaced in the text of a JSON file, but in the parsed values of a YAML file, so quotes need an escape
        Path jsonNotice = write("notice.json.txt", jsonEscape(NOTICE));
        Path yamlNotice = write("notice.txt", NOTICE);

        assertSuccess(runImport(List.of(write("realm.json", json("json", "$(env:PARITY_URI)", "$(file:UTF-8:" + jsonNotice + ")"))), SUBSTITUTION));
        assertSuccess(runImport(List.of(write("realm.yaml", yaml("yaml", "$(env:PARITY_URI)", "$(file:UTF-8:" + yamlNotice + ")"))), SUBSTITUTION));

        for (String format : List.of("json", "yaml")) {
            assertThat(format + ": redirect URI", client(format).getRedirectUris(), contains(REDIRECT_URI));
            assertThat(format + ": description", client(format).getDescription(), is(NOTICE));
            assertThat(format + ": display name", realm(format).getDisplayName(), is("Input parity"));
        }
        assertThat("client settings", comparable(client("json")), is(comparable(client("yaml"))));
    }

    @Test
    void shouldKeepTheLineBreaksOfTheSameFile() throws Exception {
        String pem = "-----BEGIN EXAMPLE-----\nZm9v\nYmFy\n-----END EXAMPLE-----\n";
        String variable = "$(file:UTF-8:" + write("example.pem", pem) + ")";

        assertSuccess(runImport(List.of(
                write("realm.json", json("json", REDIRECT_URI, variable)),
                write("realm.yaml", yaml("yaml", REDIRECT_URI, variable))), SUBSTITUTION));

        assertThat("json: description", client("json").getDescription(), is(pem));
        assertThat("yaml: description", client("yaml").getDescription(), is(pem));
    }

    @Test
    void shouldKeepVariablesWithoutSubstitution() throws Exception {
        String literal = "$(env:PARITY_URI) and $(undefined)";

        assertSuccess(runImport(List.of(
                write("realm.json", json("json", REDIRECT_URI, literal)),
                write("realm.yaml", yaml("yaml", REDIRECT_URI, literal)))));

        assertThat("json: description", client("json").getDescription(), is(literal));
        assertThat("yaml: description", client("yaml").getDescription(), is(literal));
    }

    @Test
    void shouldImportFilesOfOneRealmInTheGivenOrder() throws Exception {
        // alphabetically, the update would come first
        Path base = write("2-base.yaml", yaml("ordered", REDIRECT_URI, "From the base file"));
        Path update = write("1-update.json", """
                {"realm": "%sordered", "displayName": "From the update"}
                """.formatted(REALM_PREFIX));

        assertSuccess(runImport(List.of(base, update)));

        assertThat(realm("ordered").getDisplayName(), is("From the update"));
        assertThat(client("ordered").getDescription(), is("From the base file"));
        assertThat(client("ordered").getRedirectUris(), contains(REDIRECT_URI));
    }

    @ParameterizedTest
    @ValueSource(strings = {"json", "yaml"})
    void shouldRejectAnUndefinedVariableBeforeTheFirstChange(String format) throws Exception {
        RealmRepresentation existing = new RealmRepresentation();
        existing.setRealm(REALM_PREFIX + format);
        existing.setDisplayName("Before");
        keycloakProvider.getInstance().realms().create(existing);

        String content = "json".equals(format)
                ? json(format, REDIRECT_URI, "$(env:PARITY_UNDEFINED)")
                : yaml(format, REDIRECT_URI, "$(env:PARITY_UNDEFINED)");
        ImportRun run = runImport(List.of(write("realm." + format, content)),
                SUBSTITUTION, "--import.var-substitution.undefined-is-error=true");

        assertThat(run.output(), run.exitCode(), is(1));
        assertThat(run.output(), containsString("env:PARITY_UNDEFINED"));
        // another variable of the same process
        assertThat("the output contains the value of another variable", run.output().contains(REDIRECT_URI), is(false));
        assertThat(realm(format).getDisplayName(), is("Before"));
        assertThat(keycloakProvider.getInstance().realm(REALM_PREFIX + format).clients().findByClientId(CLIENT), hasSize(0));
    }

    private static String json(String realm, String redirectUri, String description) {
        return """
                {
                  "enabled": true,
                  "realm": "%s",
                  "displayName": "Input parity",
                  "clients": [
                    {
                      "clientId": "%s",
                      "publicClient": true,
                      "redirectUris": ["%s"],
                      "description": "%s"
                    }
                  ]
                }
                """.formatted(REALM_PREFIX + realm, CLIENT, redirectUri, description);
    }

    private static String yaml(String realm, String redirectUri, String description) {
        return """
                enabled: true
                realm: %s
                displayName: Input parity
                clients:
                  - clientId: %s
                    publicClient: true
                    redirectUris:
                      - %s
                    description: %s
                """.formatted(REALM_PREFIX + realm, CLIENT, redirectUri, description);
    }

    private static String jsonEscape(String value) throws IOException {
        String quoted = new ObjectMapper().writeValueAsString(value);
        return quoted.substring(1, quoted.length() - 1);
    }

    /** All settings of a client, without its ID and without the order of its client scopes. */
    private static Map<String, Object> comparable(ClientRepresentation client) {
        Map<String, Object> settings = new ObjectMapper().convertValue(client, new TypeReference<>() {
        });
        settings.remove("id");
        settings.put("defaultClientScopes", Set.copyOf(client.getDefaultClientScopes()));
        settings.put("optionalClientScopes", Set.copyOf(client.getOptionalClientScopes()));
        return settings;
    }

    private RealmRepresentation realm(String name) {
        return keycloakProvider.getInstance().realm(REALM_PREFIX + name).toRepresentation();
    }

    private ClientRepresentation client(String realm) {
        List<ClientRepresentation> clients = keycloakProvider.getInstance().realm(REALM_PREFIX + realm).clients().findAll().stream()
                .filter(client -> CLIENT.equals(client.getClientId())).toList();
        assertThat(realm + ": number of clients", clients, hasSize(1));
        return clients.get(0);
    }

    private Path write(String name, String content) throws IOException {
        return Files.writeString(directory.resolve(name), content);
    }

    private static void assertSuccess(ImportRun run) {
        assertThat(run.output(), run.exitCode(), is(0));
    }

    private ImportRun runImport(List<Path> files, String... options) throws IOException, InterruptedException {
        Path output = directory.resolve("output.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--import.files.locations=" + String.join(",", files.stream().map(Path::toString).toList()));
        builder.command().addAll(List.of(options));
        builder.environment().remove("PARITY_UNDEFINED");
        builder.environment().putAll(Map.of(
                "PARITY_URI", REDIRECT_URI,
                "KEYCLOAK_URL", System.getProperty("keycloak.url"),
                "KEYCLOAK_USER", System.getProperty("keycloak.user"),
                "KEYCLOAK_PASSWORD", System.getProperty("keycloak.password")));

        Process process = builder.redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertThat("import finished in time", process.waitFor(60, TimeUnit.SECONDS), is(true));
        } finally {
            process.destroyForcibly();
        }
        return new ImportRun(process.exitValue(), Files.readString(output));
    }

    private record ImportRun(int exitCode, String output) {
    }
}
