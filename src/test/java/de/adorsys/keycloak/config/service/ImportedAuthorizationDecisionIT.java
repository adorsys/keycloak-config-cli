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
import de.adorsys.keycloak.config.AbstractImportIT;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.AuthorizationResource;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.authorization.AbstractPolicyRepresentation;
import org.keycloak.representations.idm.authorization.PolicyRepresentation;
import org.keycloak.representations.idm.authorization.ResourceRepresentation;
import org.keycloak.representations.idm.authorization.RolePolicyRepresentation;
import org.keycloak.representations.idm.authorization.ScopeRepresentation;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.is;

/**
 * Asks Keycloak for permission on a resource of an application, to check that imported authorization settings really
 * decide who gets access.
 *
 * <p>Assertions only mention names and the error code of Keycloak. Never add a token to an assertion message.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class ImportedAuthorizationDecisionIT extends AbstractImportIT {
    private static final String REALM_NAME = "imported-authorization-decision";
    private static final String API = "invoice-api";
    private static final String RESOURCE = "invoice";
    private static final String SCOPE = "read";
    private static final String POLICY = "invoice readers";
    private static final String PERMISSION = "read invoices";

    /** Each user has the role with the same name. */
    private static final String ACCOUNTANT = "accountant";
    private static final String AUDITOR = "auditor";

    private static final String GRANTED = "granted " + RESOURCE + "#" + SCOPE;
    private static final String DENIED = "access_denied";

    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir
    Path directory;

    private final String password = UUID.randomUUID().toString();
    private final String clientSecret = UUID.randomUUID().toString();

    @AfterEach
    void removeRealm() {
        realm().remove();
    }

    @Test
    void shouldFollowTheImportedPolicy() throws Exception {
        runImport(ACCOUNTANT);
        checkSettings(ACCOUNTANT);
        assertThat("decision for the accountant", askPermission(ACCOUNTANT), is(GRANTED));
        assertThat("decision for the auditor", askPermission(AUDITOR), is(DENIED));

        // only the role in the policy changes, both users keep their role
        runImport(AUDITOR);
        checkSettings(AUDITOR);
        assertThat("decision for the accountant after the update", askPermission(ACCOUNTANT), is(DENIED));
        assertThat("decision for the auditor after the update", askPermission(AUDITOR), is(GRANTED));

        runImport(AUDITOR, "--import.cache.enabled=false");
        checkSettings(AUDITOR);
        assertThat("decision for the accountant after the last import", askPermission(ACCOUNTANT), is(DENIED));
        assertThat("decision for the auditor after the last import", askPermission(AUDITOR), is(GRANTED));
    }

    /** Checks that the resource has one permission, with one policy, and that nothing else can grant access to it. */
    private void checkSettings(String roleInPolicy) {
        ClientRepresentation client = realm().clients().findByClientId(API).get(0);
        AuthorizationResource authorization = realm().clients().get(client.getId()).authorization();

        List<ResourceRepresentation> resources = authorization.resources().findByName(RESOURCE);
        assertThat("resources", resources.stream().map(ResourceRepresentation::getName).toList(), contains(RESOURCE));
        assertThat("scopes of the resource",
                resources.get(0).getScopes().stream().map(ScopeRepresentation::getName).toList(), contains(SCOPE));

        // Keycloak can add a default permission for its own default resource, so look at what applies to this one
        List<PolicyRepresentation> permissions = authorization.resources().resource(resources.get(0).getId()).permissions();
        assertThat("permissions for the resource",
                permissions.stream().map(AbstractPolicyRepresentation::getName).toList(), contains(PERMISSION));
        List<PolicyRepresentation> policies = authorization.policies().policy(permissions.get(0).getId()).associatedPolicies();
        assertThat("policies of the permission",
                policies.stream().map(AbstractPolicyRepresentation::getName).toList(), contains(POLICY));
        assertThat("imported policies and permissions", authorization.policies().policies().stream()
                .map(AbstractPolicyRepresentation::getName)
                .filter(List.of(POLICY, PERMISSION)::contains).toList(), containsInAnyOrder(POLICY, PERMISSION));

        List<String> roleIds = authorization.policies().role().findById(policies.get(0).getId()).toRepresentation()
                .getRoles().stream().map(RolePolicyRepresentation.RoleDefinition::getId).toList();
        assertThat("role in the policy", roleIds, contains(realm().roles().get(roleInPolicy).toRepresentation().getId()));
    }

    /** Logs in again and asks for the scope. Returns {@link #GRANTED}, or the error code of Keycloak. */
    private String askPermission(String username) throws Exception {
        // closing it ends the session, so ask for the permission before that
        try (Keycloak login = Keycloak.getInstance(
                System.getProperty("keycloak.url"), REALM_NAME, username, password, API, clientSecret)) {
            // throws when the login itself fails, so that this does not look like a denial
            return askPermissionWith(login.tokenManager().getAccessTokenString());
        }
    }

    private static String askPermissionWith(String token) throws IOException, InterruptedException {
        String url = System.getProperty("keycloak.url").replaceAll("/+$", "");
        String form = Map.of(
                        "grant_type", "urn:ietf:params:oauth:grant-type:uma-ticket",
                        "audience", API,
                        "permission", RESOURCE + "#" + SCOPE,
                        // the list of permissions instead of a token with this list
                        "response_mode", "permissions")
                .entrySet().stream()
                .map(field -> field.getKey() + "=" + URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create(url + "/realms/" + REALM_NAME + "/protocol/openid-connect/token"))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        JsonNode body = JSON.readTree(response.body());
        if (response.statusCode() != 200) {
            return response.statusCode() == 403
                    ? body.path("error").asText()
                    : "status " + response.statusCode() + ": " + body.path("error_description").asText();
        }
        return "granted " + body.valueStream()
                .map(permission -> permission.path("rsname").asText() + "#" + permission.path("scopes").valueStream()
                        .map(JsonNode::asText).collect(Collectors.joining(",")))
                .collect(Collectors.joining(" "));
    }

    private void runImport(String roleInPolicy, String... options) throws IOException, InterruptedException {
        Path file = directory.resolve("realm.json");
        JSON.writeValue(file.toFile(), realmFile(roleInPolicy));
        Path output = directory.resolve("output.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--import.files.locations=" + file);
        builder.command().addAll(List.of(options));
        builder.environment().putAll(Map.of(
                "KEYCLOAK_URL", System.getProperty("keycloak.url"),
                "KEYCLOAK_USER", System.getProperty("keycloak.user"),
                "KEYCLOAK_PASSWORD", System.getProperty("keycloak.password")));

        Process process = builder.redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertThat("import finished in time", process.waitFor(60, TimeUnit.SECONDS), is(true));
        } finally {
            process.destroyForcibly();
        }
        assertThat(Files.readString(output), process.exitValue(), is(0));
    }

    private Map<String, Object> realmFile(String roleInPolicy) throws IOException {
        return Map.of(
                "enabled", true,
                "realm", REALM_NAME,
                "roles", Map.of("realm", List.of(Map.of("name", ACCOUNTANT), Map.of("name", AUDITOR))),
                "users", List.of(user(ACCOUNTANT), user(AUDITOR)),
                "clients", List.of(Map.of(
                        "clientId", API,
                        "secret", clientSecret,
                        "publicClient", false,
                        "directAccessGrantsEnabled", true,
                        "serviceAccountsEnabled", true,
                        "authorizationServicesEnabled", true,
                        "authorizationSettings", Map.of(
                                "policyEnforcementMode", "ENFORCING",
                                "decisionStrategy", "UNANIMOUS",
                                "scopes", List.of(Map.of("name", SCOPE)),
                                "resources", List.of(Map.of("name", RESOURCE, "scopes", List.of(Map.of("name", SCOPE)))),
                                "policies", List.of(
                                        Map.of("name", POLICY, "type", "role", "logic", "POSITIVE",
                                                "decisionStrategy", "UNANIMOUS",
                                                "config", Map.of("roles",
                                                        list(Map.of("id", roleInPolicy, "required", true)))),
                                        Map.of("name", PERMISSION, "type", "scope", "logic", "POSITIVE",
                                                "decisionStrategy", "UNANIMOUS",
                                                "config", Map.of(
                                                        "resources", list(RESOURCE),
                                                        "scopes", list(SCOPE),
                                                        "applyPolicies", list(POLICY))))))));
    }

    /** The values in a policy are lists in a string. */
    private static String list(Object value) throws IOException {
        return JSON.writeValueAsString(List.of(value));
    }

    private Map<String, Object> user(String name) {
        return Map.of(
                "username", name,
                "email", name + "@example.com",
                "firstName", "Authorization",
                "lastName", "Decision",
                "enabled", true,
                "credentials", List.of(Map.of("type", "password", "value", password)),
                "realmRoles", List.of(name));
    }

    private RealmResource realm() {
        return keycloakProvider.getInstance().realm(REALM_NAME);
    }
}
