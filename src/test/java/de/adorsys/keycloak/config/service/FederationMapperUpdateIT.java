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
import de.adorsys.keycloak.config.extensions.LdapExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.ComponentRepresentation;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.UserRepresentation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

/**
 * Keycloak deletes the users of a federation provider together with the provider. Updating a mapper must therefore not
 * recreate the provider. Uses an LDAP server in this JVM with synthetic users.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class FederationMapperUpdateIT extends AbstractImportIT {
    @RegisterExtension
    static final LdapExtension LDAP = new LdapExtension(
            "dc=example,dc=org", "embedded-ldap.ldif", "cn=admin,dc=example,dc=org", "admin123");

    private static final String REALM_NAME = "federation-mapper-update";
    private static final String PROVIDER_TYPE = "org.keycloak.storage.UserStorageProvider";
    private static final String MAPPER_TYPE = "org.keycloak.storage.ldap.mappers.LDAPStorageMapper";
    private static final String GROUP = "members";
    private static final String LINKED_USER = "jbrown";
    private static final String LOCAL_USER = "local-user";
    private static final String CHANGED_PROPERTY = "always.read.value.from.ldap";

    @TempDir
    Path directory;

    private String providerId;
    private String mapperId;
    private User linkedUser;
    private User localUser;

    @BeforeEach
    void importProviderAndCreateUsers() throws Exception {
        runImport(realmFile(List.of(ldapProvider("false"))));
        ComponentRepresentation provider = provider();
        providerId = provider.getId();
        mapperId = emailMapper().getId();

        UserRepresentation local = new UserRepresentation();
        local.setUsername(LOCAL_USER);
        local.setEmail("local-user@example.org");
        local.setEnabled(true);
        realm().users().create(local).close();

        String groupId = realm().groups().groups().get(0).getId();
        // searching for the LDAP user imports it into Keycloak
        for (String name : List.of(LINKED_USER, LOCAL_USER)) {
            realm().users().get(realm().users().search(name).get(0).getId()).joinGroup(groupId);
        }

        linkedUser = user(LINKED_USER);
        localUser = user(LOCAL_USER);
        assertThat(linkedUser.federationLink(), is(providerId));
        assertThat(linkedUser.groups(), contains(GROUP));
        assertThat(localUser.federationLink(), is(nullValue()));
        assertThat(emailMapper().getConfig().getFirst(CHANGED_PROPERTY), is("false"));
    }

    @AfterEach
    void removeRealm() {
        realm().remove();
    }

    @Test
    void shouldKeepLinkedUsersWhenAMapperIsUpdated() throws Exception {
        for (String step : List.of("update", "repeat")) {
            runImport(realmFile(List.of(ldapProvider("true"))));

            assertThat(step + ": provider", provider().getId(), is(providerId));
            assertThat(step + ": mapper", emailMapper().getId(), is(mapperId));
            assertThat(step + ": changed property", emailMapper().getConfig().getFirst(CHANGED_PROPERTY), is("true"));
            assertThat(step + ": linked user", user(LINKED_USER), is(linkedUser));
            assertThat(step + ": local user", user(LOCAL_USER), is(localUser));
        }
    }

    @Test
    void shouldKeepAnOmittedProviderWithNoDelete() throws Exception {
        Map<String, String> components = componentNames();
        assertThat("built-in components", components.size(), is(not(0)));

        runImport(realmFile(List.of()), "--import.managed.component=no-delete");

        assertThat("components", componentNames(), is(components));
        assertThat("mapper", emailMapper().getId(), is(mapperId));
        assertThat("linked user", user(LINKED_USER), is(linkedUser));
        assertThat("local user", user(LOCAL_USER), is(localUser));
    }

    private static Map<String, Object> realmFile(List<Map<String, Object>> providers) {
        return Map.of(
                "enabled", true,
                "realm", REALM_NAME,
                "groups", List.of(Map.of("name", GROUP)),
                "components", Map.of(PROVIDER_TYPE, providers));
    }

    private static Map<String, Object> ldapProvider(String alwaysReadEmail) {
        return Map.of(
                "name", "ldap",
                "providerId", "ldap",
                "subComponents", Map.of(MAPPER_TYPE, List.of(
                        attributeMapper("username", "uid", "username", "false"),
                        attributeMapper("first name", "cn", "firstName", "false"),
                        attributeMapper("last name", "sn", "lastName", "false"),
                        attributeMapper("email", "mail", "email", alwaysReadEmail))),
                "config", Map.ofEntries(
                        Map.entry("enabled", List.of("true")),
                        Map.entry("priority", List.of("0")),
                        Map.entry("editMode", List.of("READ_ONLY")),
                        Map.entry("importEnabled", List.of("true")),
                        Map.entry("vendor", List.of("other")),
                        Map.entry("connectionUrl", List.of("ldap://" + System.getProperty("JUNIT_LDAP_HOST")
                                + ":" + System.getProperty("JUNIT_LDAP_PORT"))),
                        Map.entry("authType", List.of("simple")),
                        Map.entry("bindDn", List.of("cn=admin,dc=example,dc=org")),
                        Map.entry("bindCredential", List.of("admin123")),
                        Map.entry("usersDn", List.of("ou=People,dc=example,dc=org")),
                        Map.entry("usernameLDAPAttribute", List.of("uid")),
                        Map.entry("rdnLDAPAttribute", List.of("uid")),
                        Map.entry("uuidLDAPAttribute", List.of("entryUUID")),
                        Map.entry("userObjectClasses", List.of("inetOrgPerson, organizationalPerson"))));
    }

    private static Map<String, Object> attributeMapper(String name, String ldap, String keycloak, String alwaysRead) {
        return Map.of(
                "name", name,
                "providerId", "user-attribute-ldap-mapper",
                "config", Map.of(
                        "ldap.attribute", List.of(ldap),
                        "user.model.attribute", List.of(keycloak),
                        "read.only", List.of("true"),
                        "is.mandatory.in.ldap", List.of("false"),
                        CHANGED_PROPERTY, List.of(alwaysRead)));
    }

    private void runImport(Map<String, Object> content, String... options) throws IOException, InterruptedException {
        Path file = directory.resolve("realm.json");
        new ObjectMapper().writeValue(file.toFile(), content);
        Path output = directory.resolve("output.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--import.files.locations=" + file,
                "--import.cache.enabled=false");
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

    private ComponentRepresentation provider() {
        List<ComponentRepresentation> providers = realm().components().query(null, PROVIDER_TYPE);
        assertThat("number of providers", providers, hasSize(1));
        return providers.get(0);
    }

    private ComponentRepresentation emailMapper() {
        List<ComponentRepresentation> mappers = realm().components().query(provider().getId(), MAPPER_TYPE).stream()
                .filter(mapper -> "email".equals(mapper.getName())).toList();
        assertThat("number of email mappers", mappers, hasSize(1));
        return mappers.get(0);
    }

    /**
     * By ID, because several built-in components have the same name. Keycloak before 23 also has one without a name, which
     * gets another ID with every import. It is left out.
     */
    private Map<String, String> componentNames() {
        return realm().components().query().stream()
                .filter(component -> component.getName() != null)
                .collect(Collectors.toMap(ComponentRepresentation::getId, ComponentRepresentation::getName));
    }

    private User user(String name) {
        List<UserRepresentation> users = realm().users().search(name);
        assertThat("number of users with the name " + name, users, hasSize(1));
        UserRepresentation user = realm().users().get(users.get(0).getId()).toRepresentation();
        List<String> groups = realm().users().get(user.getId()).groups().stream().map(GroupRepresentation::getName).toList();
        return new User(user.getId(), user.getFederationLink(), user.getEmail(), user.getFirstName(), groups);
    }

    private RealmResource realm() {
        return keycloakProvider.getInstance().realm(REALM_NAME);
    }

    private record User(String id, String federationLink, String email, String firstName, List<String> groups) {
    }
}
