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
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import de.adorsys.keycloak.config.AbstractImportIT;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.resource.RealmResource;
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
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.is;

/**
 * Normalizes a full export, imports the smaller file, and compares the new realm with the export.
 *
 * <p>docs/NORMALIZE.md explains how to make a new export. The baseline, the export and the server need to have the same
 * version, so the test only runs on that version.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
@EnabledIf(value = "isVersionOfExport", disabledReason = "The export to normalize is from Keycloak 26.8.3")
class NormalizedRealmRoundTripIT extends AbstractImportIT {
    private static final String EXPORT_VERSION = "26.8.3";
    private static final Path EXPORT = Path.of(
            "src/test/resources/import-files/normalized-round-trip/export-" + EXPORT_VERSION + ".json");
    private static final String REALM_NAME = "normalized-round-trip";
    private static final String CLIENT = "round-trip-app";
    private static final String CLIENT_ROLE = "reader";
    private static final String COMPOSITE_ROLE = "team-role";
    private static final String PROVIDER = "company";

    /**
     * Fields that Keycloak generates or derives: the IDs, the provider "types" (derived from "providerId"), and the
     * permissions of the administrator who reads the client ("access").
     */
    private static final Set<String> IGNORED = Set.of("id", "internalId", "containerId", "types", "access");

    /** Keycloak adds these with their default value when it creates a client, and the export does not have them. */
    private static final Set<String> DEFAULT_CLIENT_ATTRIBUTES = Set.of(
            "backchannel.logout.revoke.offline.tokens", "backchannel.logout.session.required");

    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir
    Path directory;

    static boolean isVersionOfExport() {
        return EXPORT_VERSION.equals(KEYCLOAK_VERSION);
    }

    @AfterEach
    void removeRealm() {
        if (keycloakProvider.getInstance().realms().findAll().stream().anyMatch(r -> REALM_NAME.equals(r.getRealm()))) {
            realm().remove();
        }
    }

    @Test
    void shouldRecreateTheRealmFromNormalizedYaml() throws Exception {
        normalizeAndImport("YAML", "yaml", new YAMLMapper());
    }

    @Test
    void shouldRecreateTheRealmFromNormalizedJson() throws Exception {
        normalizeAndImport("JSON", "json", JSON);
    }

    private void normalizeAndImport(String format, String extension, ObjectMapper mapper) throws Exception {
        JsonNode export = JSON.readTree(EXPORT.toFile());
        assertThat("version of the export", export.path("keycloakVersion").asText(), is(EXPORT_VERSION));

        runCli("--run.operation=NORMALIZE",
                "--normalization.files.input-locations=" + EXPORT,
                "--normalization.files.output-directory=" + directory,
                "--normalization.output-format=" + format);
        Path normalized = directory.resolve(REALM_NAME + "." + extension);
        JsonNode content = mapper.readTree(normalized.toFile());
        assertThat("customized lifespan in the file", content.path("accessTokenLifespan").asInt(), is(420));
        assertThat("default of the export", export.path("ssoSessionIdleTimeout").asInt(), is(1800));
        assertThat("default is left out of the file", content.has("ssoSessionIdleTimeout"), is(false));

        runCli("--import.files.locations=" + normalized);
        compareWith(export);

        // without the cache, so that the second run really compares and updates everything
        runCli("--import.files.locations=" + normalized, "--import.cache.enabled=false");
        compareWith(export);
    }

    private void compareWith(JsonNode export) {
        assertThat("realm settings", settings(JSON.valueToTree(realm().toRepresentation())), is(settings(export)));

        JsonNode client = JSON.valueToTree(realm().clients().findByClientId(CLIENT));
        assertThat("number of clients " + CLIENT, client.size(), is(1));
        ((ObjectNode) client.get(0).path("attributes")).remove(DEFAULT_CLIENT_ATTRIBUTES);
        assertThat("client and mapper", comparable(client.get(0)), is(comparable(find(export.path("clients"), "clientId", CLIENT))));

        JsonNode providers = JSON.valueToTree(realm().identityProviders().findAll());
        assertThat("identity providers", names(providers, "alias"), contains(PROVIDER));
        ObjectNode provider = (ObjectNode) comparable(providers.get(0));
        ObjectNode exported = (ObjectNode) comparable(find(export.path("identityProviders"), "alias", PROVIDER));
        // the export leaves out fields that are not set, the Admin API returns their default
        provider.retain(exported.properties().stream().map(Map.Entry::getKey).toList());
        assertThat("identity provider", provider, is(exported));

        assertThat("realm roles", realm().roles().list().stream().map(RoleRepresentation::getName).toList(),
                containsInAnyOrder(names(export.path("roles").path("realm"), "name").toArray()));
        RoleRepresentation role = realm().roles().get(COMPOSITE_ROLE).toRepresentation();
        assertThat("description of the role", role.getDescription(), is("Has one client role"));
        List<RoleRepresentation> composites = List.copyOf(realm().roles().get(COMPOSITE_ROLE).getRoleComposites());
        assertThat("roles in the composite role", composites.stream().map(RoleRepresentation::getName).toList(), contains(CLIENT_ROLE));
        // the role has to belong to the imported client, and not to an ID from the export
        String clientId = client.get(0).path("id").asText();
        assertThat("client of the role", composites.get(0).getContainerId(), is(clientId));
        assertThat("client roles", realm().clients().get(clientId).roles().list().stream().map(RoleRepresentation::getName).toList(),
                contains(CLIENT_ROLE));
    }

    /** All plain values of the realm itself. Names of flows are included, objects and lists are not. */
    private static Map<String, String> settings(JsonNode realm) {
        return realm.properties().stream()
                .filter(field -> field.getValue().isValueNode() && !field.getValue().isNull())
                .filter(field -> !IGNORED.contains(field.getKey()) && !"keycloakVersion".equals(field.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, field -> field.getValue().asText(), (a, b) -> a, TreeMap::new));
    }

    /** A copy without the ignored fields and nulls, with sorted lists. */
    private static JsonNode comparable(JsonNode node) {
        if (node.isObject()) {
            ObjectNode copy = JSON.createObjectNode();
            node.properties().stream()
                    .filter(field -> !IGNORED.contains(field.getKey()) && !field.getValue().isNull())
                    .forEach(field -> copy.set(field.getKey(), comparable(field.getValue())));
            return copy;
        }
        if (node.isArray()) {
            ArrayNode copy = JSON.createArrayNode();
            node.valueStream().map(NormalizedRealmRoundTripIT::comparable)
                    .sorted((a, b) -> a.toString().compareTo(b.toString()))
                    .forEach(copy::add);
            return copy;
        }
        return node;
    }

    private static JsonNode find(JsonNode list, String key, String value) {
        return list.valueStream().filter(node -> value.equals(node.path(key).asText())).findFirst().orElseThrow();
    }

    private static List<String> names(JsonNode list, String key) {
        return list.valueStream().map(node -> node.path(key).asText()).toList();
    }

    private void runCli(String... options) throws IOException, InterruptedException {
        Path output = directory.resolve("output.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString());
        builder.command().addAll(List.of(options));
        builder.environment().putAll(Map.of(
                "KEYCLOAK_URL", System.getProperty("keycloak.url"),
                "KEYCLOAK_USER", System.getProperty("keycloak.user"),
                "KEYCLOAK_PASSWORD", System.getProperty("keycloak.password")));

        Process process = builder.redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertThat("CLI finished in time", process.waitFor(60, TimeUnit.SECONDS), is(true));
        } finally {
            process.destroyForcibly();
        }
        assertThat(Files.readString(output), process.exitValue(), is(0));
    }

    private RealmResource realm() {
        return keycloakProvider.getInstance().realm(REALM_NAME);
    }
}
