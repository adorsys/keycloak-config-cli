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

import de.adorsys.keycloak.config.exception.ImportProcessingException;
import de.adorsys.keycloak.config.model.RealmImport;
import de.adorsys.keycloak.config.properties.ImportConfigProperties;
import de.adorsys.keycloak.config.properties.ImportConfigProperties.ImportBehaviorsProperties;
import de.adorsys.keycloak.config.repository.ClientRepository;
import de.adorsys.keycloak.config.repository.GroupRepository;
import de.adorsys.keycloak.config.repository.RealmRepository;
import de.adorsys.keycloak.config.repository.RoleRepository;
import de.adorsys.keycloak.config.repository.UserRepository;
import jakarta.ws.rs.ForbiddenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.sameInstance;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Client roles of a user, in particular {@code realm-management} roles that Keycloak refuses to map with 403 (#1803).
 */
class UserImportServiceClientRolesTest {
    private static final String REALM = "my-realm";
    private static final String USERNAME = "service-sync-user";
    private static final String REALM_MANAGEMENT = "realm-management";

    private final RealmRepository realmRepository = mock(RealmRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private final GroupRepository groupRepository = mock(GroupRepository.class);
    private final ClientRepository clientRepository = mock(ClientRepository.class);
    private final ImportConfigProperties importConfigProperties = mock(ImportConfigProperties.class);
    private final ImportBehaviorsProperties importBehaviorsProperties = mock(ImportBehaviorsProperties.class);

    private final UserImportService userImportService = new UserImportService(
            realmRepository, userRepository, roleRepository, groupRepository, clientRepository, importConfigProperties
    );

    @BeforeEach
    void setUp() {
        when(importConfigProperties.getBehaviors()).thenReturn(importBehaviorsProperties);

        RealmRepresentation realm = new RealmRepresentation();
        realm.setRegistrationEmailAsUsername(false);
        when(realmRepository.get(REALM)).thenReturn(realm);
        when(userRepository.search(REALM, USERNAME)).thenReturn(Optional.empty());
    }

    @Test
    void shouldExplainForbiddenAssignmentOfRealmManagementRoles() {
        List<RoleRepresentation> roles = List.of(role("view-users"), role("query-clients"));
        when(roleRepository.getClientRolesByName(REALM, REALM_MANAGEMENT, List.of("view-users", "query-clients"))).thenReturn(roles);
        ForbiddenException forbidden = mock(ForbiddenException.class);
        doThrow(forbidden).when(roleRepository).addClientRolesToUser(REALM, USERNAME, REALM_MANAGEMENT, roles);

        RealmImport realmImport = realmImport(Map.of(REALM_MANAGEMENT, List.of("view-users", "query-clients")));
        ImportProcessingException thrown = assertThrows(ImportProcessingException.class, () -> userImportService.doImport(realmImport));

        assertThat(thrown.getMessage(), containsString(
                "Cannot assign the roles [view-users, query-clients] of client 'realm-management' for user 'service-sync-user'"
                        + " in realm 'my-realm': Keycloak refused it with 403 Forbidden."));
        assertThat(thrown.getMessage(), containsString("'adminPermissionsEnabled: true'"));
        assertThat(thrown.getMessage(), containsString("a realm admin (role 'realm-admin' of client 'realm-management')"));
        assertThat(thrown.getCause(), is(sameInstance(forbidden)));
    }

    @Test
    void shouldExplainForbiddenRemovalOfRealmManagementRoles() {
        when(roleRepository.getUserClientLevelRoles(REALM, USERNAME))
                .thenReturn(Map.of(REALM_MANAGEMENT, List.of("view-users", "query-clients")));
        List<RoleRepresentation> roles = List.of(role("query-clients"));
        when(roleRepository.getClientRolesByName(REALM, REALM_MANAGEMENT, List.of("query-clients"))).thenReturn(roles);
        doThrow(mock(ForbiddenException.class)).when(roleRepository).removeClientRolesForUser(REALM, USERNAME, REALM_MANAGEMENT, roles);

        RealmImport realmImport = realmImport(Map.of(REALM_MANAGEMENT, List.of("view-users")));
        ImportProcessingException thrown = assertThrows(ImportProcessingException.class, () -> userImportService.doImport(realmImport));

        assertThat(thrown.getMessage(), containsString(
                "Cannot remove the roles [query-clients] of client 'realm-management' for user 'service-sync-user'"));
    }

    @Test
    void shouldPassOnForbiddenAssignmentOfOtherClientRoles() {
        List<RoleRepresentation> roles = List.of(role("reader"));
        when(roleRepository.getClientRolesByName(REALM, "my-app", List.of("reader"))).thenReturn(roles);
        ForbiddenException forbidden = mock(ForbiddenException.class);
        doThrow(forbidden).when(roleRepository).addClientRolesToUser(REALM, USERNAME, "my-app", roles);

        RealmImport realmImport = realmImport(Map.of("my-app", List.of("reader")));
        ForbiddenException thrown = assertThrows(ForbiddenException.class, () -> userImportService.doImport(realmImport));

        assertThat(thrown, is(sameInstance(forbidden)));
    }

    @Test
    void shouldAssignPermittedRealmManagementRoles() {
        List<RoleRepresentation> roles = List.of(role("view-users"));
        when(roleRepository.getClientRolesByName(REALM, REALM_MANAGEMENT, List.of("view-users"))).thenReturn(roles);
        when(clientRepository.getByClientId(REALM, REALM_MANAGEMENT)).thenReturn(new ClientRepresentation());

        assertDoesNotThrow(() -> userImportService.doImport(realmImport(Map.of(REALM_MANAGEMENT, List.of("view-users")))));

        verify(roleRepository).addClientRolesToUser(REALM, USERNAME, REALM_MANAGEMENT, roles);
    }

    private static RealmImport realmImport(Map<String, List<String>> clientRoles) {
        UserRepresentation user = new UserRepresentation();
        user.setUsername(USERNAME);
        user.setEnabled(true);
        user.setClientRoles(clientRoles);

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm(REALM);
        realmImport.setUsers(List.of(user));
        return realmImport;
    }

    private static RoleRepresentation role(String name) {
        RoleRepresentation role = new RoleRepresentation();
        role.setName(name);
        return role;
    }
}
