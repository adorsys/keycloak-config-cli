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
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.stream.IntStream;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

/**
 * A realm with many clients and groups. Every client has a role, and the group with the same number has that role.
 * The content only depends on the size, so runs with the same size can be compared.
 */
final class LargeRealm {
    /** Page size of Keycloak for lists without an explicit maximum. */
    static final int PAGE_SIZE = 100;
    private static final String CLIENT = "large-client-";
    private static final String GROUP = "large-group-";
    private static final String ROLE = "reader";

    private final String name;
    private final int size;

    LargeRealm(String name, int size) {
        this.name = name;
        this.size = size;
    }

    /** @param updated whether the last client has another description, and the client and group before it are removed */
    private List<Integer> numbers(boolean updated) {
        return IntStream.range(0, size).filter(i -> !updated || i != size - 2).boxed().toList();
    }

    private static String client(int number) {
        return String.format("%s%05d", CLIENT, number);
    }

    private static String group(int number) {
        return String.format("%s%05d", GROUP, number);
    }

    private String description(int number, boolean updated) {
        return updated && number == size - 1 ? "updated" : "initial";
    }

    Path write(Path directory, boolean updated) throws IOException {
        List<Integer> numbers = numbers(updated);
        Map<String, List<Map<String, String>>> clientRoles = new TreeMap<>();
        numbers.forEach(i -> clientRoles.put(client(i), List.of(Map.of("name", ROLE))));

        Path file = directory.resolve(name + ".json");
        new ObjectMapper().writeValue(file.toFile(), Map.of(
                "enabled", true,
                "realm", name,
                "clients", numbers.stream().map(i -> Map.of(
                        "clientId", client(i), "description", description(i, updated), "publicClient", true)).toList(),
                "roles", Map.of("client", clientRoles),
                "groups", numbers.stream().map(i -> Map.of(
                        "name", group(i), "clientRoles", Map.of(client(i), List.of(ROLE)))).toList()));
        return file;
    }

    /** Runs the packaged JAR and returns how long its process took. Keycloak is already running. */
    static Duration runImport(Path file, boolean cache) throws IOException, InterruptedException {
        Path output = file.resolveSibling("output.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--import.files.locations=" + file,
                "--import.cache.enabled=" + cache);
        builder.environment().putAll(Map.of(
                "KEYCLOAK_URL", System.getProperty("keycloak.url"),
                "KEYCLOAK_USER", System.getProperty("keycloak.user"),
                "KEYCLOAK_PASSWORD", System.getProperty("keycloak.password")));

        long start = System.nanoTime();
        Process process = builder.redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertThat("import finished in time", process.waitFor(30, TimeUnit.MINUTES), is(true));
            Duration duration = Duration.ofNanos(System.nanoTime() - start);
            assertThat(Files.readString(output), process.exitValue(), is(0));
            return duration;
        } finally {
            process.destroyForcibly();
        }
    }

    /** Reads every page of Keycloak itself, so that it does not depend on how the CLI reads them. */
    void verify(RealmResource realm, boolean updated) {
        List<Integer> numbers = numbers(updated);

        List<ClientRepresentation> clients = readPages((first, max) -> realm.clients().findAll(null, null, null, first, max))
                .stream().filter(client -> client.getClientId().startsWith(CLIENT)).toList();
        assertComplete("clients", numbers.stream().map(LargeRealm::client).toList(),
                clients.stream().map(ClientRepresentation::getClientId).toList());
        assertComplete("client descriptions", numbers.stream().map(i -> client(i) + " " + description(i, updated)).toList(),
                clients.stream().map(client -> client.getClientId() + " " + client.getDescription()).toList());

        List<GroupRepresentation> groups = readPages((first, max) -> realm.groups().groups(first, max));
        assertComplete("groups", numbers.stream().map(LargeRealm::group).toList(),
                groups.stream().map(GroupRepresentation::getName).toList());

        // around the page boundaries and at both ends
        for (int i : new TreeSet<>(List.of(0, PAGE_SIZE - 1, PAGE_SIZE, 2 * PAGE_SIZE - 1, 2 * PAGE_SIZE, size - 3, size - 1))) {
            List<ClientRepresentation> client = clients.stream().filter(c -> client(i).equals(c.getClientId())).toList();
            List<GroupRepresentation> group = groups.stream().filter(g -> group(i).equals(g.getName())).toList();
            assertThat(client(i), client, hasSize(1));
            assertThat(group(i), group, hasSize(1));
            assertThat("roles of " + group(i),
                    realm.groups().group(group.get(0).getId()).roles().clientLevel(client.get(0).getId()).listAll()
                            .stream().map(RoleRepresentation::getName).toList(), contains(ROLE));
        }
    }

    private static <T> List<T> readPages(BiFunction<Integer, Integer, List<T>> readPage) {
        List<T> all = new ArrayList<>();
        List<T> page;
        do {
            page = readPage.apply(all.size(), PAGE_SIZE);
            all.addAll(page);
        } while (page.size() == PAGE_SIZE);
        return all;
    }

    /** Fails on missing, unexpected and duplicate entries. */
    static void assertComplete(String type, List<String> expected, List<String> actual) {
        Set<String> missing = new TreeSet<>(expected);
        actual.forEach(missing::remove);
        assertThat(type + ": missing", missing, is(Set.of()));

        Set<String> unexpected = new TreeSet<>(actual);
        expected.forEach(unexpected::remove);
        assertThat(type + ": unexpected", unexpected, is(Set.of()));

        Set<String> seen = new HashSet<>();
        assertThat(type + ": duplicates", actual.stream().filter(name -> !seen.add(name)).toList(), is(List.of()));
    }
}
