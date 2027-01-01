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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.TokenVerifier;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.AccessToken;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.KeysMetadataRepresentation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;

/**
 * Checks the roles in the access token that an application receives: a group has a composite role, and only the roles in
 * the scope of the client may appear in the token.
 *
 * <p>Assertions only mention role names. Never add a token to an assertion message.
 */
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class ImportedRoleClaimsIT extends AbstractImportIT {
    private static final String REALM_NAME = "imported-role-claims";
    private static final String GROUP = "team";
    private static final String MEMBER = "member";
    private static final String OTHER_USER = "other-user";
    /** The client that users log in with. */
    private static final String LOGIN_CLIENT = "claims-login";
    /** The application that the client role belongs to. */
    private static final String API = "claims-api";

    private static final String COMPOSITE_ROLE = "team-role";
    private static final String CLIENT_ROLE = "reader";
    private static final String REALM_ROLE_OUT_OF_SCOPE = "hidden-role";
    private static final String CLIENT_ROLE_OUT_OF_SCOPE = "hidden-reader";

    @TempDir
    Path directory;

    private final String password = UUID.randomUUID().toString();

    @AfterEach
    void removeRealm() {
        realm().remove();
    }

    @Test
    void shouldOnlyIssueTheRolesOfTheGroupInTheScopeOfTheClient() throws Exception {
        runImport(List.of(GROUP));
        assertThat("groups of the member", groupsOf(MEMBER), contains(GROUP));
        assertThat("groups of the other user", groupsOf(OTHER_USER), is(empty()));

        assertThat("roles of the member", rolesInTokenOf(MEMBER),
                is(Set.of(COMPOSITE_ROLE, API + "/" + CLIENT_ROLE)));
        assertThat("roles of the other user", rolesInTokenOf(OTHER_USER), is(Set.of()));

        runImport(List.of());
        assertThat("groups of the former member", groupsOf(MEMBER), is(empty()));

        assertThat("roles of the former member", rolesInTokenOf(MEMBER), is(Set.of()));
    }

    /** Logs in again, and returns the imported roles in the access token. Built-in roles are left out. */
    private Set<String> rolesInTokenOf(String username) throws Exception {
        AccessToken token;
        try (Keycloak login = Keycloak.getInstance(
                System.getProperty("keycloak.url"), REALM_NAME, username, password, LOGIN_CLIENT)) {
            token = verify(login.tokenManager().getAccessTokenString());
        }

        Set<String> imported = Set.of(COMPOSITE_ROLE, REALM_ROLE_OUT_OF_SCOPE);
        Set<String> roles = new TreeSet<>();
        if (token.getRealmAccess() != null && token.getRealmAccess().getRoles() != null) {
            token.getRealmAccess().getRoles().stream().filter(imported::contains).forEach(roles::add);
        }
        if (token.getResourceAccess(API) != null) {
            token.getResourceAccess(API).getRoles().forEach(role -> roles.add(API + "/" + role));
        }
        return roles;
    }

    /** Checks the signature, issuer, subject and lifetime, as an application does. */
    private AccessToken verify(String token) throws Exception {
        TokenVerifier<AccessToken> verifier = TokenVerifier.create(token, AccessToken.class);
        String keyId = verifier.getHeader().getKeyId();
        KeysMetadataRepresentation.KeyMetadataRepresentation key = realm().keys().getKeyMetadata().getKeys().stream()
                .filter(candidate -> keyId.equals(candidate.getKid()))
                .findFirst().orElseThrow();
        PublicKey publicKey = KeyFactory.getInstance("RSA")
                .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(key.getPublicKey())));

        String issuer = System.getProperty("keycloak.url").replaceAll("/+$", "") + "/realms/" + REALM_NAME;
        return verifier
                .withChecks(new TokenVerifier.RealmUrlCheck(issuer), TokenVerifier.SUBJECT_EXISTS_CHECK, TokenVerifier.IS_ACTIVE)
                .publicKey(publicKey)
                .verify()
                .getToken();
    }

    private void runImport(List<String> groupsOfMember) throws IOException, InterruptedException {
        Path file = directory.resolve("realm.json");
        new ObjectMapper().writeValue(file.toFile(), realmFile(groupsOfMember));
        Path output = directory.resolve("output.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--import.files.locations=" + file,
                // groups that are not in the file are removed from the user
                "--import.users.merge-groups=false");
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

    private Map<String, Object> realmFile(List<String> groupsOfMember) {
        return Map.of(
                "enabled", true,
                "realm", REALM_NAME,
                "clients", List.of(
                        Map.of("clientId", API, "publicClient", true, "standardFlowEnabled", false),
                        Map.of(
                                "clientId", LOGIN_CLIENT,
                                "publicClient", true,
                                "directAccessGrantsEnabled", true,
                                "fullScopeAllowed", false,
                                // without the built-in scope "roles", so that only the mappers below add roles. The scope
                                // "basic" adds the subject since Keycloak 25
                                "defaultClientScopes", List.of(VersionUtil.ge(KEYCLOAK_VERSION, "25") ? "basic" : "profile"),
                                "protocolMappers", List.of(
                                        roleMapper("realm roles", "oidc-usermodel-realm-role-mapper", "realm_access.roles"),
                                        roleMapper("client roles", "oidc-usermodel-client-role-mapper",
                                                "resource_access.${client_id}.roles")))),
                "roles", Map.of(
                        "realm", List.of(
                                Map.of("name", COMPOSITE_ROLE, "composite", true,
                                        "composites", Map.of("client", Map.of(API, List.of(CLIENT_ROLE)))),
                                Map.of("name", REALM_ROLE_OUT_OF_SCOPE)),
                        "client", Map.of(API, List.of(
                                Map.of("name", CLIENT_ROLE), Map.of("name", CLIENT_ROLE_OUT_OF_SCOPE)))),
                "scopeMappings", List.of(Map.of("client", LOGIN_CLIENT, "roles", List.of(COMPOSITE_ROLE))),
                "clientScopeMappings", Map.of(API, List.of(
                        Map.of("client", LOGIN_CLIENT, "roles", List.of(CLIENT_ROLE)))),
                "groups", List.of(Map.of(
                        "name", GROUP,
                        "realmRoles", List.of(COMPOSITE_ROLE, REALM_ROLE_OUT_OF_SCOPE),
                        "clientRoles", Map.of(API, List.of(CLIENT_ROLE_OUT_OF_SCOPE)))),
                "users", List.of(user(MEMBER, groupsOfMember), user(OTHER_USER, List.of())));
    }

    private static Map<String, Object> roleMapper(String name, String type, String claim) {
        return Map.of(
                "name", name,
                "protocol", "openid-connect",
                "protocolMapper", type,
                "config", Map.of(
                        "claim.name", claim,
                        "jsonType.label", "String",
                        "multivalued", "true",
                        "access.token.claim", "true"));
    }

    private Map<String, Object> user(String name, List<String> groups) {
        return Map.of(
                "username", name,
                "email", name + "@example.com",
                "firstName", "Role",
                "lastName", "Claims",
                "enabled", true,
                "credentials", List.of(Map.of("type", "password", "value", password)),
                "groups", groups);
    }

    private List<String> groupsOf(String username) {
        String id = realm().users().search(username, true).get(0).getId();
        return realm().users().get(id).groups().stream().map(GroupRepresentation::getName).toList();
    }

    private RealmResource realm() {
        return keycloakProvider.getInstance().realm(REALM_NAME);
    }
}
