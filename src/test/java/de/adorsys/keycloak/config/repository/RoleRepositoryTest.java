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

import de.adorsys.keycloak.config.provider.KeycloakProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.keycloak.admin.client.resource.ClientResource;
import org.keycloak.admin.client.resource.ClientsResource;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.RolesResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoleRepositoryTest {

    private static final String REALM = "test-realm";

    @Mock
    private RealmRepository realmRepository;
    @Mock
    private ClientRepository clientRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private KeycloakProvider keycloakProvider;
    @Mock
    private RealmResource realmResource;
    @Mock
    private ClientsResource clientsResource;
    @Mock
    private ClientResource firstClientResource;
    @Mock
    private ClientResource secondClientResource;
    @Mock
    private RolesResource firstRolesResource;
    @Mock
    private RolesResource secondRolesResource;

    @Test
    void getClientRoles_shouldReadClientsThroughPagedClientRepository() {
        RoleRepository repository = new RoleRepository(realmRepository, clientRepository, userRepository, keycloakProvider);

        when(realmRepository.getResource(REALM)).thenReturn(realmResource);
        when(realmResource.clients()).thenReturn(clientsResource);
        when(clientRepository.getAll(REALM)).thenReturn(List.of(client("id-1", "first"), client("id-2", "second")));
        when(clientsResource.get("id-1")).thenReturn(firstClientResource);
        when(clientsResource.get("id-2")).thenReturn(secondClientResource);
        when(firstClientResource.roles()).thenReturn(firstRolesResource);
        when(secondClientResource.roles()).thenReturn(secondRolesResource);
        when(firstRolesResource.list()).thenReturn(List.of(role("role-a")));
        when(secondRolesResource.list()).thenReturn(List.of());

        Map<String, List<RoleRepresentation>> result = repository.getClientRoles(REALM);

        assertThat(result).containsOnlyKeys("first", "second");
        assertThat(result.get("first")).extracting(RoleRepresentation::getName).containsExactly("role-a");
        assertThat(result.get("second")).isEmpty();
        verify(clientsResource, never()).findAll();
    }

    private static ClientRepresentation client(String id, String clientId) {
        ClientRepresentation client = new ClientRepresentation();
        client.setId(id);
        client.setClientId(clientId);
        return client;
    }

    private static RoleRepresentation role(String name) {
        RoleRepresentation role = new RoleRepresentation();
        role.setName(name);
        return role;
    }
}
