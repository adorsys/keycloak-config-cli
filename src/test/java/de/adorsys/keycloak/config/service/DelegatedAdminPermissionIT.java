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

import com.fasterxml.jackson.databind.ObjectMapper;
import de.adorsys.keycloak.config.AbstractImportIT;
import de.adorsys.keycloak.config.util.VersionUtil;
import jakarta.ws.rs.ClientErrorException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.AuthorizationResource;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.keycloak.representations.idm.authorization.AbstractPolicyRepresentation;
import org.keycloak.representations.idm.authorization.PolicyRepresentation;
import org.keycloak.representations.idm.authorization.ResourceRepresentation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;

/**
 * Logs in as an administrator who may only manage one group, to check that an imported fine-grained admin permission
 * (FGAP v2) applies to that group and to nothing else.
 *
 * <p>Needs Keycloak 26.2 with the feature "admin-fine-grained-authz:v2", which is on by default. The administrator has
 * no admin role at all.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
@EnabledIf(value = "isKeycloak262orHigher", disabledReason = "FGAP V2 only available in Keycloak 26.2+")
class DelegatedAdminPermissionIT extends AbstractImportIT {
    private static final String REALM_NAME = "delegated-admin-permission";
    private static final String DELEGATED_ADMIN = "team-manager";
    private static final String FIRST = "first-team";
    private static final String SECOND = "second-team";
    private static final String POLICY = "team managers";
    private static final String PERMISSION = "manage one team";
    private static final String ATTRIBUTE = "changed-by-delegated-admin";

    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir
    Path directory;

    private final String password = UUID.randomUUID().toString();

    static boolean isKeycloak262orHigher() {
        return VersionUtil.ge(KEYCLOAK_VERSION, "26.2");
    }

    @AfterEach
    void removeRealm() {
        realm().remove();
    }

    @Test
    void shouldOnlyAllowChangesToTheGroupInTheImportedPermission() throws Exception {
        runImport(FIRST);
        checkSettings(FIRST);
        checkAccess("first import", FIRST, SECOND);

        runImport(SECOND);
        checkSettings(SECOND);
        checkAccess("permission moved to the other group", SECOND, FIRST);
    }

    /** Checks the settings with the account of the setup, so that a skipped part of the import cannot look like a denial. */
    private void checkSettings(String target) {
        UserRepresentation user = realm().users().search(DELEGATED_ADMIN, true).get(0);
        assertThat("admin roles of the delegated administrator",
                realm().users().get(user.getId()).roles().getAll().getClientMappings() == null, is(true));
        assertThat("realm roles of the delegated administrator",
                realm().users().get(user.getId()).roles().realmLevel().listEffective().stream()
                        .map(RoleRepresentation::getName).toList(), not(hasItem("admin")));

        // Keycloak only has this client when fine-grained permissions are on
        List<ClientRepresentation> clients = realm().clients().findByClientId("admin-permissions");
        assertThat("number of clients for admin permissions", clients.size(), is(1));
        String clientId = clients.get(0).getId();
        AuthorizationResource authorization = realm().clients().get(clientId).authorization();
        List<PolicyRepresentation> permissions = authorization.policies().policies().stream()
                .filter(policy -> PERMISSION.equals(policy.getName())).toList();
        assertThat("number of permissions", permissions.size(), is(1));

        var permission = authorization.policies().policy(permissions.get(0).getId());
        assertThat("policies of the permission", permission.associatedPolicies().stream()
                .map(AbstractPolicyRepresentation::getName).toList(), contains(POLICY));
        // the name of the resource is the ID of the group
        assertThat("group in the permission", permission.resources().stream().map(ResourceRepresentation::getName).toList(),
                contains(group(target).getId()));
    }

    private void checkAccess(String step, String allowed, String denied) {
        // a new login, and so a new token, each time
        try (Keycloak delegated = Keycloak.getInstance(
                System.getProperty("keycloak.url"), REALM_NAME, DELEGATED_ADMIN, password, "admin-cli")) {
            delegated.tokenManager().getAccessToken();

            assertThat(step + ": status for " + allowed, change(delegated, allowed, step), is(204));
            assertThat(step + ": value of " + allowed, attributeOf(allowed), is(step));

            String before = attributeOf(denied);
            assertThat(step + ": status for " + denied, change(delegated, denied, step), is(403));
            assertThat(step + ": value of " + denied, attributeOf(denied), is(before));
        }
    }

    /** Sets the attribute of a group as the delegated administrator, and returns the HTTP status. */
    private int change(Keycloak delegated, String name, String value) {
        GroupRepresentation group = group(name);
        group.singleAttribute(ATTRIBUTE, value);
        try {
            delegated.realm(REALM_NAME).groups().group(group.getId()).update(group);
            return 204;
        } catch (ClientErrorException error) {
            return error.getResponse().getStatus();
        }
    }

    private String attributeOf(String name) {
        Map<String, List<String>> attributes = group(name).getAttributes();
        return attributes == null || !attributes.containsKey(ATTRIBUTE) ? null : attributes.get(ATTRIBUTE).get(0);
    }

    /** Reads the group with the account of the setup. */
    private GroupRepresentation group(String name) {
        return realm().getGroupByPath("/" + name);
    }

    private void runImport(String target) throws IOException, InterruptedException {
        Path file = directory.resolve("realm.json");
        JSON.writeValue(file.toFile(), realmFile(target));
        Path output = directory.resolve("output.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--import.files.locations=" + file);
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

    private Map<String, Object> realmFile(String target) throws IOException {
        return Map.of(
                "enabled", true,
                "realm", REALM_NAME,
                "adminPermissionsEnabled", true,
                "groups", List.of(Map.of("name", FIRST), Map.of("name", SECOND)),
                "users", List.of(Map.of(
                        "username", DELEGATED_ADMIN,
                        "email", DELEGATED_ADMIN + "@example.com",
                        "firstName", "Delegated",
                        "lastName", "Administrator",
                        "enabled", true,
                        "credentials", List.of(Map.of("type", "password", "value", password)))),
                "clients", List.of(Map.of(
                        "clientId", "admin-permissions",
                        "authorizationSettings", Map.of(
                                "policies", List.of(
                                        Map.of("name", POLICY, "type", "user", "logic", "POSITIVE",
                                                "decisionStrategy", "UNANIMOUS",
                                                "config", Map.of("users", list(DELEGATED_ADMIN))),
                                        Map.of("name", PERMISSION, "type", "scope", "logic", "POSITIVE",
                                                "decisionStrategy", "UNANIMOUS",
                                                "config", Map.of(
                                                        "defaultResourceType", "Groups",
                                                        "resources", list("$/" + target),
                                                        "scopes", list("manage"),
                                                        "applyPolicies", list(POLICY)))),
                                "authorizationSchema", Map.of("resourceTypes", Map.of("Groups", Map.of(
                                        "type", "Groups",
                                        "scopes", List.of("view", "manage", "view-members", "manage-members",
                                                "impersonate-members", "manage-membership"))))))));
    }

    /** The values in a policy are lists in a string. */
    private static String list(String value) throws IOException {
        return JSON.writeValueAsString(List.of(value));
    }

    private RealmResource realm() {
        return keycloakProvider.getInstance().realm(REALM_NAME);
    }
}
