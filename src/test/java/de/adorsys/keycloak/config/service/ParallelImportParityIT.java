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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.RoleMappingResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;

/**
 * Imports the same resources into two realms, one of them with {@code import.parallel=true}, and compares how the
 * resources refer to each other. Every import runs the packaged JAR in its own process.
 */
@Timeout(value = 300, unit = TimeUnit.SECONDS)
class ParallelImportParityIT extends AbstractImportIT {
    private static final String SEQUENTIAL = "parity-sequential";
    private static final String PARALLEL = "parity-parallel";
    private static final int SIZE = 5;
    private static final int LAST = SIZE - 1;

    @TempDir
    Path directory;

    @AfterEach
    void removeRealms() {
        keycloakProvider.getInstance().realms().findAll().stream()
                .map(RealmRepresentation::getRealm)
                .filter(name -> SEQUENTIAL.equals(name) || PARALLEL.equals(name))
                .forEach(name -> realm(name).remove());
    }

    @Test
    void shouldCreateTheSameRealm() throws Exception {
        importBoth(0, SIZE);

        assertSameRealm("create", 0, SIZE);
    }

    @Test
    @DisabledIfSystemProperty(named = "keycloak.version", matches = "25\\.0\\.1", disabledReason = "Keycloak 25.0.1 has known issues with parallel imports causing HTTP 500 errors. See https://github.com/keycloak/keycloak/issues/40689")
    void shouldUpdateTheSameRealm() throws Exception {
        importBoth(0, SIZE);
        Map<String, Map<String, String>> created = Map.of(SEQUENTIAL, readIds(SEQUENTIAL), PARALLEL, readIds(PARALLEL));

        // other memberships, and the last group is removed
        importBoth(1, LAST);
        assertSameRealm("update", 1, LAST);
        assertSameIds("update", created);

        importBoth(1, LAST);
        assertSameRealm("repeat", 1, LAST);
        assertSameIds("repeat", created);
    }

    /**
     * Resource 0 is the same in every import. The others refer to the resource that is {@code shift} places further.
     */
    private static Map<String, Object> realmFile(String realm, int shift, int groupCount) {
        return Map.of(
                "enabled", true,
                "realm", realm,
                "clientScopes", create(SIZE, i -> Map.of("name", "scope" + i, "protocol", "openid-connect")),
                "clients", create(SIZE, i -> Map.of(
                        "clientId", "client" + i,
                        "publicClient", true,
                        "defaultClientScopes", List.of("scope" + i, "scope" + target(i, shift, SIZE)))),
                "roles", Map.of(
                        "realm", create(SIZE, i -> Map.of("name", "role" + i)),
                        "client", IntStream.range(0, SIZE).boxed().collect(Collectors.toMap(
                                i -> "client" + i, i -> List.of(Map.of("name", "reader"))))),
                "groups", create(groupCount, i -> Map.of(
                        "name", "group" + i,
                        "realmRoles", List.of("role" + target(i, shift, SIZE)),
                        "subGroups", List.of(Map.of("name", "team" + i)))),
                "users", create(SIZE, i -> Map.of(
                        "username", "user" + i,
                        "enabled", true,
                        "groups", List.of("/group" + target(i, shift, groupCount), "/group0/team0"),
                        "realmRoles", List.of("role" + target(i, shift, SIZE)),
                        "clientRoles", Map.of("client" + target(i, shift, SIZE), List.of("reader")))));
    }

    private static int target(int index, int shift, int size) {
        return index == 0 ? 0 : (index + shift) % size;
    }

    private static List<Map<String, Object>> create(int count, IntFunction<Map<String, Object>> resource) {
        return IntStream.range(0, count).mapToObj(resource).toList();
    }

    private void importBoth(int shift, int groupCount) throws IOException, InterruptedException {
        runImport(SEQUENTIAL, false, realmFile(SEQUENTIAL, shift, groupCount));
        runImport(PARALLEL, true, realmFile(PARALLEL, shift, groupCount));
    }

    private void assertSameRealm(String step, int shift, int groupCount) {
        Set<String> sequential = readRelations(SEQUENTIAL);
        assertThat(step + ": group memberships of the sequential import",
                sequential.stream().filter(relation -> relation.startsWith("user") && relation.contains("-> group /")).collect(Collectors.toSet()),
                is(expectedMemberships(shift, groupCount)));

        Set<String> parallel = readRelations(PARALLEL);
        assertThat(step + ": missing after the parallel import", difference(sequential, parallel), is(empty()));
        assertThat(step + ": only after the parallel import", difference(parallel, sequential), is(empty()));
        // also fails on a name that exists twice
        assertThat(step + ": resources", readIds(PARALLEL).keySet(), is(readIds(SEQUENTIAL).keySet()));
    }

    private static Set<String> expectedMemberships(int shift, int groupCount) {
        Set<String> memberships = new TreeSet<>();
        for (int i = 0; i < SIZE; i++) {
            memberships.add("user" + i + " -> group /group" + target(i, shift, groupCount));
            memberships.add("user" + i + " -> group /group0/team0");
        }
        return memberships;
    }

    private void assertSameIds(String step, Map<String, Map<String, String>> created) {
        for (String realm : List.of(SEQUENTIAL, PARALLEL)) {
            Map<String, String> expected = new TreeMap<>(created.get(realm));
            expected.remove("group /group" + LAST);
            expected.remove("group /group" + LAST + "/team" + LAST);
            assertThat(step + ": IDs in " + realm, readIds(realm), is(expected));
        }
    }

    private static Set<String> difference(Set<String> first, Set<String> second) {
        Set<String> difference = new TreeSet<>(first);
        difference.removeAll(second);
        return difference;
    }

    /** IDs by type and name. */
    private Map<String, String> readIds(String realmName) {
        RealmResource realm = realm(realmName);
        Map<String, String> ids = new TreeMap<>();
        realm.clientScopes().findAll().forEach(scope -> addId(ids, "scope " + scope.getName(), scope.getId()));
        clients(realm).forEach(client -> addId(ids, "client " + client.getClientId(), client.getId()));
        realm.roles().list().stream().filter(role -> role.getName().startsWith("role"))
                .forEach(role -> addId(ids, "role " + role.getName(), role.getId()));
        groups(realm).forEach(group -> addId(ids, "group " + group.getPath(), group.getId()));
        realm.users().list(0, 100).forEach(user -> addId(ids, "user " + user.getUsername(), user.getId()));
        return ids;
    }

    private static void addId(Map<String, String> ids, String name, String id) {
        assertThat("second resource with the name: " + name, ids.put(name, id), is(nullValue()));
    }

    /** Relations between resources by name, for example {@code user1 -> group /group2}. */
    private Set<String> readRelations(String realmName) {
        RealmResource realm = realm(realmName);
        Set<String> relations = new TreeSet<>();
        Map<String, String> clientIds = new HashMap<>();

        for (ClientRepresentation client : clients(realm)) {
            clientIds.put(client.getClientId(), client.getId());
            client.getDefaultClientScopes().forEach(scope -> relations.add(client.getClientId() + " -> default scope " + scope));
            client.getOptionalClientScopes().forEach(scope -> relations.add(client.getClientId() + " -> optional scope " + scope));
            realm.clients().get(client.getId()).roles().list()
                    .forEach(role -> relations.add(client.getClientId() + " -> own role " + role.getName()));
        }
        for (GroupRepresentation group : groups(realm)) {
            addRoles(relations, "group " + group.getPath(), realm.groups().group(group.getId()).roles(), clientIds);
        }
        for (UserRepresentation user : realm.users().list(0, 100)) {
            realm.users().get(user.getId()).groups()
                    .forEach(group -> relations.add(user.getUsername() + " -> group " + group.getPath()));
            addRoles(relations, user.getUsername(), realm.users().get(user.getId()).roles(), clientIds);
        }
        return relations;
    }

    private static void addRoles(Set<String> relations, String owner, RoleMappingResource roles, Map<String, String> clientIds) {
        roles.realmLevel().listAll().stream().map(RoleRepresentation::getName)
                // named after the realm
                .filter(role -> !role.startsWith("default-roles-"))
                .forEach(role -> relations.add(owner + " -> role " + role));
        clientIds.forEach((clientId, id) -> roles.clientLevel(id).listAll()
                .forEach(role -> relations.add(owner + " -> role " + clientId + "/" + role.getName())));
    }

    private static List<ClientRepresentation> clients(RealmResource realm) {
        return realm.clients().findAll().stream().filter(client -> client.getClientId().matches("client\\d+")).toList();
    }

    private static List<GroupRepresentation> groups(RealmResource realm) {
        List<GroupRepresentation> groups = new ArrayList<>();
        for (GroupRepresentation group : realm.groups().groups()) {
            groups.add(group);
            String team = group.getPath() + "/team" + group.getName().substring("group".length());
            groups.add(realm.getGroupByPath(team));
        }
        return groups;
    }

    private RealmResource realm(String name) {
        return keycloakProvider.getInstance().realm(name);
    }

    private void runImport(String realm, boolean parallel, Map<String, Object> content) throws IOException, InterruptedException {
        Path file = directory.resolve(realm + ".json");
        new ObjectMapper().writeValue(file.toFile(), content);
        Path output = directory.resolve("output.log");

        Process process = importProcess(file, parallel, output).start();
        try {
            assertThat(realm + ": import finished in time", process.waitFor(90, TimeUnit.SECONDS), is(true));
        } finally {
            process.destroyForcibly();
        }
        assertThat(realm + ":\n" + Files.readString(output), process.exitValue(), is(0));
    }

    private static ProcessBuilder importProcess(Path file, boolean parallel, Path output) {
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                // use several threads on a small machine, too
                "-Djava.util.concurrent.ForkJoinPool.common.parallelism=4",
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--import.files.locations=" + file,
                "--import.cache.enabled=false",
                "--import.parallel=" + parallel);
        builder.environment().putAll(Map.of(
                "KEYCLOAK_URL", System.getProperty("keycloak.url"),
                "KEYCLOAK_USER", System.getProperty("keycloak.user"),
                "KEYCLOAK_PASSWORD", System.getProperty("keycloak.password")));
        return builder.redirectErrorStream(true).redirectOutput(output.toFile());
    }
}
