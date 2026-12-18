/*-
 * ---license-start
 * keycloak-config-cli
 * ---
 * Copyright (C) 2017 - 2025 adorsys GmbH & Co. KG @ https://adorsys.com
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
import de.adorsys.keycloak.config.provider.KeycloakProvider;
import de.adorsys.keycloak.config.repository.AuthenticationFlowRepository;
import de.adorsys.keycloak.config.repository.ClientRepository;
import de.adorsys.keycloak.config.repository.ClientScopeRepository;
import de.adorsys.keycloak.config.service.state.StateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.AuthenticationFlowRepresentation;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.ProtocolMapperRepresentation;
import org.keycloak.representations.idm.authorization.ResourceServerRepresentation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.ws.rs.ForbiddenException;

import static de.adorsys.keycloak.config.properties.ImportConfigProperties.ImportManagedProperties.ImportManagedPropertiesValues.FULL;
import static de.adorsys.keycloak.config.properties.ImportConfigProperties.ImportManagedProperties.ImportManagedPropertiesValues.NO_DELETE;
import static de.adorsys.keycloak.config.service.ClientImportService.REALM_MANAGEMENT_CLIENT_ID;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ClientImportServiceTest {

    private ClientRepository clientRepository;
    private ClientScopeRepository clientScopeRepository;
    private AuthenticationFlowRepository authenticationFlowRepository;
    private ImportConfigProperties importConfigProperties;
    private ImportConfigProperties.ImportManagedProperties managedProperties;
    private ImportConfigProperties.ImportRemoteStateProperties remoteStateProperties;
    private StateService stateService;
    private KeycloakProvider keycloakProvider;

    private ClientImportService service;

    @BeforeEach
    void setUp() {
        clientRepository = mock(ClientRepository.class);
        clientScopeRepository = mock(ClientScopeRepository.class);
        authenticationFlowRepository = mock(AuthenticationFlowRepository.class);
        importConfigProperties = mock(ImportConfigProperties.class);
        managedProperties = mock(ImportConfigProperties.ImportManagedProperties.class);
        remoteStateProperties = mock(ImportConfigProperties.ImportRemoteStateProperties.class);
        stateService = mock(StateService.class);
        keycloakProvider = mock(KeycloakProvider.class);

        when(importConfigProperties.getManaged()).thenReturn(managedProperties);
        when(managedProperties.getClient()).thenReturn(NO_DELETE);
        when(importConfigProperties.getRemoteState()).thenReturn(remoteStateProperties);
        when(remoteStateProperties.isEnabled()).thenReturn(false);
        when(stateService.getClients()).thenReturn(List.of());
        when(importConfigProperties.isParallel()).thenReturn(false);
        when(importConfigProperties.isValidate()).thenReturn(false);
        when(keycloakProvider.isFgapV2Active()).thenReturn(false);

        service = new ClientImportService(
                clientRepository,
                clientScopeRepository,
                authenticationFlowRepository,
                importConfigProperties,
                stateService,
                keycloakProvider
        );
    }

    @Test
    void shouldSkipAdminPermissionsClientWhenFgapV2Active() {
        when(keycloakProvider.isFgapV2Active()).thenReturn(true);

        ClientRepresentation adminPermissions = new ClientRepresentation();
        adminPermissions.setClientId(ClientImportService.ADMIN_PERMISSIONS_CLIENT_ID);

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test-realm");
        realmImport.setClients(List.of(adminPermissions));

        service.doImport(realmImport);

        verifyNoInteractions(clientRepository);
    }

    @Test
    void shouldCreateAdminPermissionsClientWhenFgapV2InactiveAndMissing() {
        when(keycloakProvider.isFgapV2Active()).thenReturn(false);
        when(clientRepository.searchByClientId("test-realm", "admin-permissions")).thenReturn(Optional.empty());

        ClientRepresentation adminPermissions = new ClientRepresentation();
        adminPermissions.setClientId("admin-permissions");

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test-realm");
        realmImport.setClients(List.of(adminPermissions));

        assertThrows(ImportProcessingException.class, () -> service.doImport(realmImport));

        // Creating system clients is forbidden: ensure we exercised that branch
        verify(clientRepository, times(1)).searchByClientId("test-realm", "admin-permissions");
        verify(clientRepository, never()).create(anyString(), any());
    }

    @Test
    void shouldThrowWhenAuthorizationSettingsWithBearerOnlyAndValidationEnabled() {
        when(importConfigProperties.isValidate()).thenReturn(true);

        ClientRepresentation client = new ClientRepresentation();
        client.setClientId("my-client");
        client.setBearerOnly(true);
        client.setAuthorizationSettings(new ResourceServerRepresentation());

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test-realm");
        realmImport.setClients(List.of(client));

        assertThrows(ImportProcessingException.class, () -> service.doImport(realmImport));
        verify(clientRepository, never()).create(anyString(), any());
    }

    @Test
    void shouldNotDeleteAdminPermissionsClientWhenFgapV2Active() {
        when(managedProperties.getClient()).thenReturn(FULL);
        when(keycloakProvider.isFgapV2Active()).thenReturn(true);

        ClientRepresentation imported = new ClientRepresentation();
        imported.setClientId("keep");
        imported.setDefaultClientScopes(List.of());
        imported.setOptionalClientScopes(List.of());

        ClientRepresentation existingAdminPermissions = new ClientRepresentation();
        existingAdminPermissions.setClientId("admin-permissions");

        ClientRepresentation existingOther = new ClientRepresentation();
        existingOther.setClientId("remove-me");

        ClientRepresentation existingKeep = new ClientRepresentation();
        existingKeep.setClientId("keep");
        existingKeep.setDefaultClientScopes(List.of());
        existingKeep.setOptionalClientScopes(List.of());

        when(clientRepository.getAll("test-realm")).thenReturn(List.of(existingAdminPermissions, existingOther));
        when(clientRepository.searchByClientId("test-realm", "keep")).thenReturn(Optional.of(existingKeep));

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test-realm");
        realmImport.setClients(List.of(imported));

        service.doImport(realmImport);

        verify(clientRepository, times(1)).remove("test-realm", existingOther);
        verify(clientRepository, never()).remove("test-realm", existingAdminPermissions);
    }

    @Test
    void shouldSkipRealmManagementClientUpdateWhenKeycloakForbidsIt() {
        ClientRepresentation existing = realmManagementClient("existing description");
        ClientRepresentation imported = realmManagementClient("changed description");
        imported.setProtocolMappers(List.of(new ProtocolMapperRepresentation()));
        imported.setDefaultClientScopes(List.of("profile"));

        when(clientRepository.searchByClientId("test-realm", REALM_MANAGEMENT_CLIENT_ID)).thenReturn(Optional.of(existing));
        doThrow(new ForbiddenException()).when(clientRepository).update(eq("test-realm"), any());

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test-realm");
        realmImport.setClients(List.of(imported));

        service.doImport(realmImport);

        verify(clientRepository, times(1)).update(eq("test-realm"), any());
        verify(clientRepository, never()).getProtocolMappers(anyString(), anyString());
        verifyNoInteractions(clientScopeRepository);
    }

    @Test
    void shouldFailWhenKeycloakForbidsUpdateOfOtherClient() {
        ClientRepresentation existing = new ClientRepresentation();
        existing.setClientId("my-client");
        existing.setDescription("existing description");

        ClientRepresentation imported = new ClientRepresentation();
        imported.setClientId("my-client");
        imported.setDescription("changed description");

        when(clientRepository.searchByClientId("test-realm", "my-client")).thenReturn(Optional.of(existing));
        doThrow(new ForbiddenException()).when(clientRepository).update(eq("test-realm"), any());

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test-realm");
        realmImport.setClients(List.of(imported));

        assertThrows(ImportProcessingException.class, () -> service.doImport(realmImport));
    }

    @Test
    void shouldSkipAdminPermissionsClientInFlowBindingOverridesWhenFgapV2Active() {
        when(keycloakProvider.isFgapV2Active()).thenReturn(true);

        ClientRepresentation adminPermissions = new ClientRepresentation();
        adminPermissions.setClientId(ClientImportService.ADMIN_PERMISSIONS_CLIENT_ID);
        adminPermissions.setAuthenticationFlowBindingOverrides(Map.of());

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test-realm");
        realmImport.setClients(List.of(adminPermissions));

        service.doImportDependencies(realmImport);

        verifyNoInteractions(clientRepository);
    }

    @Test
    void shouldSkipExplicitSystemClientFlowOverrideWithoutServerInfo() {
        ClientRepresentation systemClient = new ClientRepresentation();
        systemClient.setClientId(ClientImportService.ADMIN_PERMISSIONS_CLIENT_ID);
        systemClient.setAuthenticationFlowBindingOverrides(Map.of("browser", "browser"));

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test-realm");
        realmImport.setAdminPermissionsEnabled(true);
        realmImport.setClients(List.of(systemClient));

        service.doImportDependencies(realmImport);

        verifyNoInteractions(clientRepository, authenticationFlowRepository);
    }

    @Test
    void shouldSkipAdminPermissionsClientWhenRealmEnablesAdminPermissionsWithoutServerInfo() {
        ClientRepresentation systemClient = new ClientRepresentation();
        systemClient.setClientId(ClientImportService.ADMIN_PERMISSIONS_CLIENT_ID);
        systemClient.setDescription("changed description");

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test-realm");
        realmImport.setAdminPermissionsEnabled(true);
        realmImport.setClients(List.of(systemClient));

        service.doImport(realmImport);

        verifyNoInteractions(clientRepository);
    }

    @Test
    void shouldNotDeleteAdminPermissionsClientWhenRealmEnablesAdminPermissionsWithoutServerInfo() {
        when(managedProperties.getClient()).thenReturn(FULL);
        ClientRepresentation systemClient = new ClientRepresentation();
        systemClient.setClientId(ClientImportService.ADMIN_PERMISSIONS_CLIENT_ID);
        when(clientRepository.getAll("test-realm")).thenReturn(List.of(systemClient));

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test-realm");
        realmImport.setAdminPermissionsEnabled(true);
        realmImport.setClients(List.of());

        service.doImport(realmImport);

        verify(clientRepository, never()).remove(anyString(), any());
    }

    @Test
    void shouldNotSkipClientWhoseDisplayNameIsAdminPermissions() {
        when(keycloakProvider.isFgapV2Active()).thenReturn(true);
        ClientRepresentation client = new ClientRepresentation();
        client.setClientId("my-client");
        client.setName(ClientImportService.ADMIN_PERMISSIONS_CLIENT_ID);

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test-realm");
        realmImport.setClients(List.of(client));

        service.doImport(realmImport);

        verify(clientRepository).searchByClientId("test-realm", "my-client");
    }

    @Test
    void shouldSkipAdminPermissionsFlowOverrideWhenFgapV2IsNotDetectedAndKeycloakForbidsIt() {
        ClientRepresentation existing = new ClientRepresentation();
        existing.setClientId(ClientImportService.ADMIN_PERMISSIONS_CLIENT_ID);
        existing.setAuthenticationFlowBindingOverrides(Map.of());
        when(clientRepository.getByClientId("test-realm", ClientImportService.ADMIN_PERMISSIONS_CLIENT_ID)).thenReturn(existing);

        AuthenticationFlowRepresentation browserFlow = new AuthenticationFlowRepresentation();
        browserFlow.setId("browser-flow-id");
        when(authenticationFlowRepository.getByAlias("test-realm", "browser")).thenReturn(browserFlow);
        doThrow(new ForbiddenException()).when(clientRepository).update(eq("test-realm"), any());

        ClientRepresentation imported = new ClientRepresentation();
        imported.setClientId(ClientImportService.ADMIN_PERMISSIONS_CLIENT_ID);
        imported.setAuthenticationFlowBindingOverrides(Map.of("browser", "browser"));

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test-realm");
        realmImport.setClients(List.of(imported));

        service.doImportDependencies(realmImport);

        verify(clientRepository).update(eq("test-realm"), argThat(client ->
                "browser-flow-id".equals(client.getAuthenticationFlowBindingOverrides().get("browser"))));
    }

    @Test
    void shouldSkipAdminPermissionsClientUpdateWhenKeycloakForbidsIt() {
        ClientRepresentation existing = new ClientRepresentation();
        existing.setClientId(ClientImportService.ADMIN_PERMISSIONS_CLIENT_ID);
        existing.setDescription("existing description");

        ClientRepresentation imported = new ClientRepresentation();
        imported.setClientId(ClientImportService.ADMIN_PERMISSIONS_CLIENT_ID);
        imported.setDescription("changed description");
        imported.setProtocolMappers(List.of(new ProtocolMapperRepresentation()));
        imported.setDefaultClientScopes(List.of("profile"));

        when(clientRepository.searchByClientId("test-realm", ClientImportService.ADMIN_PERMISSIONS_CLIENT_ID))
                .thenReturn(Optional.of(existing));
        doThrow(new ForbiddenException()).when(clientRepository).update(eq("test-realm"), any());

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test-realm");
        realmImport.setClients(List.of(imported));

        service.doImport(realmImport);

        verify(clientRepository, times(1)).update(eq("test-realm"), any());
        verify(clientRepository, never()).getProtocolMappers(anyString(), anyString());
        verifyNoInteractions(clientScopeRepository);
    }

    @Test
    void shouldNotReadSecretOfRealmManagementClient() {
        givenExistingClient("app-realm", REALM_MANAGEMENT_CLIENT_ID);

        service.doImport(realmImportWithClient("app-realm", REALM_MANAGEMENT_CLIENT_ID));

        verify(clientRepository, never()).getClientSecret(anyString(), anyString());
        verify(clientRepository, never()).update(anyString(), any());
    }

    @Test
    void shouldNotReadSecretOfRealmClientInMasterRealm() {
        givenRealmClient("master", "master-realm", "true");
        givenRealmClient("master", "app-realm-realm", "true");

        service.doImport(realmImportWithClient("master", "app-realm-realm"));

        verify(clientRepository, never()).getClientSecret(anyString(), anyString());
        verify(clientRepository, never()).update(anyString(), any());
    }

    @Test
    void shouldNotReadSecretOfRealmClientInCustomizedAdminRealm() {
        givenRealmClient("admin", "admin-realm", "true");
        givenRealmClient("admin", "app-realm-realm", "true");

        service.doImport(realmImportWithClient("admin", "app-realm-realm"));

        verify(clientRepository, never()).getClientSecret(anyString(), anyString());
        verify(clientRepository, never()).update(anyString(), any());
    }

    @Test
    void shouldReadSecretOfOrdinaryRealmManagementClientInAdminRealm() {
        givenRealmClient("ops", "ops-realm", "true");
        givenRealmClient("ops", REALM_MANAGEMENT_CLIENT_ID, "false");
        givenRealmClient("ops", "audit-realm", "true");
        when(clientRepository.getClientSecret("ops", REALM_MANAGEMENT_CLIENT_ID)).thenReturn("old-secret");

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("ops");
        realmImport.setClients(List.of(
                clientWithSecret(REALM_MANAGEMENT_CLIENT_ID, "new-secret"),
                clientWithSecret("audit-realm", "**********")));

        service.doImport(realmImport);

        verify(clientRepository).update(eq("ops"), argThat(client -> REALM_MANAGEMENT_CLIENT_ID.equals(client.getClientId())
                && "new-secret".equals(client.getSecret())));
        verify(clientRepository, never()).getClientSecret("ops", "audit-realm");
    }

    @Test
    void shouldTreatMasterAsAdminRealmWhenKeycloakDoesNotReportRealmClients() {
        givenExistingClient("master", "master-realm");
        givenExistingClient("master", "app-realm-realm");

        service.doImport(realmImportWithClient("master", "app-realm-realm"));

        verify(clientRepository, never()).getClientSecret(anyString(), anyString());
    }

    @Test
    void shouldStillFailWhenSecretOfRegularClientIsForbidden() {
        givenExistingClient("app-realm", "my-client");
        when(clientRepository.getClientSecret("app-realm", "my-client")).thenThrow(new ForbiddenException());

        RealmImport realmImport = realmImportWithClient("app-realm", "my-client");

        assertThrows(ForbiddenException.class, () -> service.doImport(realmImport));
    }

    @Test
    void shouldStillReadSecretOfClientEndingWithRealmOutsideAdminRealm() {
        givenRealmClient("app-realm", REALM_MANAGEMENT_CLIENT_ID, "true");
        givenRealmClient("app-realm", "app-realm-realm", "false");
        when(clientRepository.getClientSecret("app-realm", "app-realm-realm")).thenReturn("**********");

        service.doImport(realmImportWithClient("app-realm", "app-realm-realm"));

        verify(clientRepository).getClientSecret("app-realm", "app-realm-realm");
    }

    @Test
    void shouldNotDeleteRealmClientsOfCustomizedAdminRealm() {
        when(managedProperties.getClient()).thenReturn(FULL);
        givenRealmClient("ops", "ops-realm", "true");

        ClientRepresentation appRealmClient = new ClientRepresentation();
        appRealmClient.setClientId("app-realm-realm");
        ClientRepresentation other = new ClientRepresentation();
        other.setClientId("remove-me");
        when(clientRepository.getAll("ops")).thenReturn(List.of(appRealmClient, other));

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("ops");
        realmImport.setClients(List.of());

        service.doImport(realmImport);

        verify(clientRepository).remove("ops", other);
        verify(clientRepository, never()).remove("ops", appRealmClient);
    }

    @Test
    void shouldNotUpdateClientWhenFlowBindingOverridesAreNotDeclaredAndEmpty() {
        ClientRepresentation existing = new ClientRepresentation();
        existing.setClientId("app-realm-realm");
        existing.setAuthenticationFlowBindingOverrides(Map.of());
        when(clientRepository.getByClientId("admin", "app-realm-realm")).thenReturn(existing);

        service.doImportDependencies(realmImportWithClient("admin", "app-realm-realm"));

        verify(clientRepository, never()).update(anyString(), any());
    }

    @Test
    void shouldStillClearDeclaredFlowBindingOverridesWhenImportOmitsThem() {
        ClientRepresentation existing = new ClientRepresentation();
        existing.setClientId("app");
        existing.setAuthenticationFlowBindingOverrides(Map.of("browser", "flow-id"));
        when(clientRepository.getByClientId("app-realm", "app")).thenReturn(existing);

        service.doImportDependencies(realmImportWithClient("app-realm", "app"));

        verify(clientRepository).update(eq("app-realm"), argThat(client ->
                client.getAuthenticationFlowBindingOverrides().containsKey("browser")
                        && client.getAuthenticationFlowBindingOverrides().get("browser") == null));
    }

    private void givenRealmClient(String realmName, String clientId, String realmClient) {
        ClientRepresentation client = givenExistingClient(realmName, clientId);
        client.setAttributes(new HashMap<>(Map.of("realm_client", realmClient)));
    }

    private static ClientRepresentation clientWithSecret(String clientId, String secret) {
        ClientRepresentation client = new ClientRepresentation();
        client.setClientId(clientId);
        client.setSecret(secret);
        return client;
    }

    private ClientRepresentation givenExistingClient(String realmName, String clientId) {
        ClientRepresentation client = new ClientRepresentation();
        client.setClientId(clientId);
        client.setSecret("**********");
        client.setDefaultClientScopes(List.of());
        client.setOptionalClientScopes(List.of());
        when(clientRepository.searchByClientId(realmName, clientId)).thenReturn(Optional.of(client));
        return client;
    }

    private static RealmImport realmImportWithClient(String realmName, String clientId) {
        ClientRepresentation client = new ClientRepresentation();
        client.setClientId(clientId);

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm(realmName);
        realmImport.setClients(List.of(client));
        return realmImport;
    }

    private static ClientRepresentation realmManagementClient(String description) {
        ClientRepresentation client = new ClientRepresentation();
        client.setClientId(REALM_MANAGEMENT_CLIENT_ID);
        client.setDescription(description);
        return client;
    }
}
