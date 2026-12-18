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

package de.adorsys.keycloak.config.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.keycloak.admin.client.resource.GroupsResource;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.GroupRepresentation;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupRepositoryTest {

    private static final String REALM = "test-realm";

    @Mock
    private RealmRepository realmRepository;
    @Mock
    private RealmResource realmResource;
    @Mock
    private GroupsResource groupsResource;

    private GroupRepository repository;

    @BeforeEach
    void setUp() {
        repository = new GroupRepository(realmRepository, null, null, null);

        when(realmRepository.getResource(REALM)).thenReturn(realmResource);
        when(realmResource.groups()).thenReturn(groupsResource);
    }

    @Test
    void searchByName_shouldUseExactSearchAndKeepOnlyTheTopLevelGroup() {
        // A sub-group with the same name makes Keycloak also return its top-level parent
        when(groupsResource.groups("Shared", true, null, null, true))
                .thenReturn(List.of(group("parent-id", "Parent"), group("shared-id", "Shared")));

        assertThat(repository.searchByName(REALM, "Shared")).map(GroupRepresentation::getId).contains("shared-id");
        verify(groupsResource, never()).groups();
    }

    @Test
    void searchByName_shouldNotMatchWhenOnlyASubGroupHasTheName() {
        when(groupsResource.groups("Shared", true, null, null, true)).thenReturn(List.of(group("parent-id", "Parent")));

        assertThat(repository.searchByName(REALM, "Shared")).isEmpty();
    }

    private static GroupRepresentation group(String id, String name) {
        GroupRepresentation group = new GroupRepresentation();
        group.setId(id);
        group.setName(name);
        return group;
    }
}
