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

import de.adorsys.keycloak.config.exception.KeycloakRepositoryException;
import de.adorsys.keycloak.config.model.RealmImport;
import de.adorsys.keycloak.config.properties.ImportConfigProperties;
import de.adorsys.keycloak.config.repository.ClientRepository;
import de.adorsys.keycloak.config.repository.GroupRepository;
import de.adorsys.keycloak.config.repository.RealmRepository;
import de.adorsys.keycloak.config.repository.RoleRepository;
import de.adorsys.keycloak.config.repository.UserRepository;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.InternalServerErrorException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Client role assignment for users, in particular roles of {@code realm-management} that are missing or cannot be
 * assigned with fine-grained admin permissions v2 (#1803).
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
    private final ImportConfigProperties.ImportBehaviorsProperties behaviors =
            mock(ImportConfigProperties.ImportBehaviorsProperties.class);

    private UserImportService service;

    @BeforeEach
    void setUp() {
        service = new UserImportService(
                realmRepository, userRepository, roleRepository, groupRepository, clientRepository, importConfigProperties);

        when(importConfigProperties.getBehaviors()).thenReturn(behaviors);

        RealmRepresentation realm = new RealmRepresentation();
        realm.setRegistrationEmailAsUsername(false);
        when(realmRepository.get(REALM)).thenReturn(realm);
        when(userRepository.search(REALM, USERNAME)).thenReturn(Optional.empty());
    }

    @Test
    void shouldSkipMissingRealmManagementRoleWithWarningAndAssignTheOthers() {
        when(roleRepository.getClientRolesByName(REALM, REALM_MANAGEMENT, List.of("query-clients")))
                .thenThrow(new KeycloakRepositoryException(
                        "Cannot find client role '%s' for client '%s' within realm '%s'", "query-clients", REALM_MANAGEMENT, REALM));
        when(roleRepository.getClientRolesByName(REALM, REALM_MANAGEMENT, List.of("view-users")))
                .thenReturn(List.of(role("view-users")));

        assertDoesNotThrow(() -> service.doImport(realmImport(user(Map.of(REALM_MANAGEMENT, List.of("query-clients", "view-users"))))));

        verify(userRepository).create(eq(REALM), any(UserRepresentation.class));
        verify(roleRepository).addClientRolesToUser(eq(REALM), eq(USERNAME), eq(REALM_MANAGEMENT), argThat(roles ->
                roles.size() == 1 && "view-users".equals(roles.get(0).getName())));
    }

    @Test
    void shouldNotCallKeycloakWhenEveryRealmManagementRoleIsMissing() {
        when(roleRepository.getClientRolesByName(REALM, REALM_MANAGEMENT, List.of("query-clients")))
                .thenThrow(new KeycloakRepositoryException("missing"));

        assertDoesNotThrow(() -> service.doImport(realmImport(user(Map.of(REALM_MANAGEMENT, List.of("query-clients"))))));

        verify(userRepository).create(eq(REALM), any(UserRepresentation.class));
        verify(roleRepository, never()).addClientRolesToUser(any(), any(), any(), anyList());
    }

    @Test
    void shouldAssignRealmManagementRolesOneByOneWhenKeycloakRefusesTheBatch() {
        RoleRepresentation queryClients = role("query-clients");
        RoleRepresentation viewUsers = role("view-users");
        when(roleRepository.getClientRolesByName(REALM, REALM_MANAGEMENT, List.of("query-clients")))
                .thenReturn(List.of(queryClients));
        when(roleRepository.getClientRolesByName(REALM, REALM_MANAGEMENT, List.of("view-users")))
                .thenReturn(List.of(viewUsers));

        WebApplicationException forbidden = webException(ForbiddenException.class, 403);
        doThrow(forbidden).when(roleRepository)
                .addClientRolesToUser(REALM, USERNAME, REALM_MANAGEMENT, List.of(queryClients, viewUsers));
        doThrow(forbidden).when(roleRepository)
                .addClientRolesToUser(REALM, USERNAME, REALM_MANAGEMENT, List.of(queryClients));

        assertDoesNotThrow(() -> service.doImport(realmImport(user(Map.of(REALM_MANAGEMENT, List.of("query-clients", "view-users"))))));

        verify(roleRepository).addClientRolesToUser(REALM, USERNAME, REALM_MANAGEMENT, List.of(queryClients));
        verify(roleRepository).addClientRolesToUser(REALM, USERNAME, REALM_MANAGEMENT, List.of(viewUsers));
        verify(roleRepository, times(3)).addClientRolesToUser(eq(REALM), eq(USERNAME), eq(REALM_MANAGEMENT), anyList());
    }

    @Test
    void shouldStillFailForOtherErrorsOnRealmManagementRoles() {
        RoleRepresentation queryClients = role("query-clients");
        when(roleRepository.getClientRolesByName(REALM, REALM_MANAGEMENT, List.of("query-clients")))
                .thenReturn(List.of(queryClients));
        WebApplicationException serverError = webException(InternalServerErrorException.class, 500);
        doThrow(serverError).when(roleRepository)
                .addClientRolesToUser(REALM, USERNAME, REALM_MANAGEMENT, List.of(queryClients));

        RealmImport realmImport = realmImport(user(Map.of(REALM_MANAGEMENT, List.of("query-clients"))));
        assertThrows(InternalServerErrorException.class, () -> service.doImport(realmImport));
    }

    @Test
    void shouldStillFailForMissingRolesOfOtherClients() {
        when(roleRepository.getClientRolesByName(REALM, "my-app", List.of("missing-role")))
                .thenThrow(new KeycloakRepositoryException("missing"));

        RealmImport realmImport = realmImport(user(Map.of("my-app", List.of("missing-role"))));
        assertThrows(KeycloakRepositoryException.class, () -> service.doImport(realmImport));
    }

    @Test
    void shouldAssignValidRealmManagementRolesUnchanged() {
        RoleRepresentation viewUsers = role("view-users");
        when(roleRepository.getClientRolesByName(REALM, REALM_MANAGEMENT, List.of("view-users")))
                .thenReturn(List.of(viewUsers));

        assertDoesNotThrow(() -> service.doImport(realmImport(user(Map.of(REALM_MANAGEMENT, List.of("view-users"))))));

        verify(roleRepository, times(1)).addClientRolesToUser(REALM, USERNAME, REALM_MANAGEMENT, List.of(viewUsers));
    }

    @Test
    void shouldSkipForbiddenRemovalOfRealmManagementRoles() {
        when(roleRepository.getUserClientLevelRoles(REALM, USERNAME))
                .thenReturn(Map.of(REALM_MANAGEMENT, List.of("view-users", "query-clients")));
        RoleRepresentation queryClients = role("query-clients");
        when(roleRepository.getClientRolesByName(REALM, REALM_MANAGEMENT, List.of("query-clients")))
                .thenReturn(List.of(queryClients));
        doThrow(webException(ForbiddenException.class, 403)).when(roleRepository)
                .removeClientRolesForUser(REALM, USERNAME, REALM_MANAGEMENT, List.of(queryClients));

        assertDoesNotThrow(() -> service.doImport(realmImport(user(Map.of(REALM_MANAGEMENT, List.of("view-users"))))));

        verify(roleRepository).removeClientRolesForUser(REALM, USERNAME, REALM_MANAGEMENT, List.of(queryClients));
    }

    private static <T extends WebApplicationException> T webException(Class<T> type, int status) {
        Response response = mock(Response.class);
        when(response.getStatus()).thenReturn(status);
        T exception = mock(type);
        when(exception.getResponse()).thenReturn(response);
        return exception;
    }

    private static UserRepresentation user(Map<String, List<String>> clientRoles) {
        UserRepresentation user = new UserRepresentation();
        user.setUsername(USERNAME);
        user.setEnabled(true);
        user.setClientRoles(clientRoles);
        return user;
    }

    private static RealmImport realmImport(UserRepresentation user) {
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
