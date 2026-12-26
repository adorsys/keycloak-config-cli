/*-
 * ---license-start
 * keycloak-config-cli
 * ---
 * Copyright (C) 2017 - 2021 adorsys GmbH & Co. KG @ https://adorsys.com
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
import de.adorsys.keycloak.config.configuration.TestConfiguration;
import de.adorsys.keycloak.config.model.RealmImport;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static java.util.stream.Collectors.toMap;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class ManagedGroupBoundariesIT extends AbstractImportIT {
    private static final String OMITTED = "100_create_realm_without_groups.json";
    private static final String EMPTY = "101_update_realm_with_empty_groups.json";
    private static final String PARENT = "102_update_realm_add_managed_group.json";
    private static final List<String> MANUAL = List.of("/Before", "/After");
    private static final List<String> ALL = List.of("/Before", "/After", "/Managed Group", "/Managed Group/Child");

    ManagedGroupBoundariesIT() {
        resourcePath = "import-files/groups";
    }

    private static Stream<Arguments> managementCases() {
        // Update file, remote state, top-level mode, subgroup mode, surviving paths.
        return Stream.of(
                arguments(OMITTED, true, "full", "full", ALL),
                arguments(EMPTY, true, "full", "full", MANUAL),
                arguments(EMPTY, true, "no-delete", "full", ALL),
                arguments(EMPTY, false, "full", "full", List.of()),
                arguments(PARENT, true, "full", "full", List.of("/Before", "/After", "/Managed Group")),
                arguments(PARENT, true, "full", "no-delete", ALL)
        );
    }

    @ParameterizedTest(name = "{0}, remote-state={1}, group={2}, sub-group={3}")
    @MethodSource("managementCases")
    void reconcilesOnlyManagedGroups(String file, boolean remoteState, String group, String subGroup, List<String> survivors) throws IOException {
        String name = "group-boundaries-" + UUID.randomUUID();
        RealmRepresentation initial = new RealmRepresentation();
        initial.setRealm(name);
        initial.setEnabled(true);
        initial.setGroups(List.of(group("Before")));
        UserRepresentation member = new UserRepresentation();
        member.setUsername("member");
        initial.setUsers(List.of(member));

        var admin = keycloakProvider.getInstance();
        RealmResource realm = admin.realm(name);
        admin.realms().create(initial);
        try {
            keycloakProvider.refreshToken();
            // Always seed with remote state enabled so the first manual group survives setup.
            RealmImport seed = fixture(PARENT, name);
            seed.getGroups().get(0).setSubGroups(List.of(group("Child")));
            realmImportService.doImport(seed);
            try (var response = realm.groups().add(group("After"))) {
                assertEquals(201, response.getStatus());
            }

            Map<String, String> ids = groupIds(realm);
            assertEquals(ALL.size(), ids.size());
            var user = realm.users().get(keycloakRepository.getUser(name, "member").getId());
            ALL.forEach(path -> user.joinGroup(ids.get(path)));
            assertEquals(ids, idsByPath(user.groups().stream()));
            Map<String, String> expected = survivors.stream().collect(toMap(path -> path, ids::get));

            new ApplicationContextRunner()
                    .withInitializer(new ConfigDataApplicationContextInitializer())
                    .withUserConfiguration(TestConfiguration.class)
                    .withPropertyValues("import.files.locations=classpath:import-files/groups",
                            "import.cache.enabled=false", "import.remote-state.enabled=" + remoteState,
                            "import.managed.group=" + group, "import.managed.sub-group=" + subGroup)
                    .run(context -> {
                        var importer = context.getBean(RealmImportService.class);
                        for (int run = 1; run <= 2; run++) {
                            importer.doImport(fixture(file, name));
                            assertEquals(expected, groupIds(realm), "Groups after import " + run);
                            assertEquals(expected, idsByPath(user.groups().stream()), "Membership after import " + run);
                        }
                        if ("no-delete".equals(group)) {
                            RealmImport update = fixture(PARENT, name);
                            update.getGroups().get(0).setAttributes(Map.of("team", List.of("updated")));
                            importer.doImport(update);
                            assertEquals(List.of("updated"), realm.getGroupByPath("/Managed Group").getAttributes().get("team"));
                        }
                    });
        } finally {
            realm.remove();
        }
    }

    private RealmImport fixture(String file, String name) throws IOException {
        RealmImport input = getFirstImport(file);
        input.setRealm(name);
        return input;
    }

    private static GroupRepresentation group(String name) {
        GroupRepresentation group = new GroupRepresentation();
        group.setName(name);
        return group;
    }

    private static Map<String, String> groupIds(RealmResource realm) {
        return idsByPath(realm.partialExport(true, false).getGroups().stream()
                .flatMap(group -> Stream.concat(Stream.of(group), group.getSubGroups().stream())));
    }

    private static Map<String, String> idsByPath(Stream<GroupRepresentation> groups) {
        return groups.collect(toMap(GroupRepresentation::getPath, GroupRepresentation::getId));
    }
}
