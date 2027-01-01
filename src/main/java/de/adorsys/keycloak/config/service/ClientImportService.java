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
import de.adorsys.keycloak.config.provider.KeycloakProvider;
import de.adorsys.keycloak.config.repository.AuthenticationFlowRepository;
import de.adorsys.keycloak.config.repository.ClientRepository;
import de.adorsys.keycloak.config.repository.ClientScopeRepository;
import de.adorsys.keycloak.config.service.dryrun.DryRunPlan;
import de.adorsys.keycloak.config.service.state.StateService;
import de.adorsys.keycloak.config.util.ClientScopeUtil;
import de.adorsys.keycloak.config.util.CloneUtil;
import de.adorsys.keycloak.config.util.KeycloakUtil;
import de.adorsys.keycloak.config.util.ParallelUtil;
import de.adorsys.keycloak.config.util.ProtocolMapperUtil;
import de.adorsys.keycloak.config.util.ResponseUtil;
import org.apache.commons.lang3.ArrayUtils;
import org.keycloak.common.util.CollectionUtil;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.ClientScopeRepresentation;
import org.keycloak.representations.idm.ProtocolMapperRepresentation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import jakarta.ws.rs.WebApplicationException;

import static de.adorsys.keycloak.config.properties.ImportConfigProperties.ImportManagedProperties.ImportManagedPropertiesValues.FULL;
import static java.lang.Boolean.TRUE;

@Service
@SuppressWarnings({"java:S1192"})
@ConditionalOnProperty(prefix = "run", name = "operation", havingValue = "IMPORT", matchIfMissing = true)
public class ClientImportService {
    private static final Logger logger = LoggerFactory.getLogger(ClientImportService.class);

    private static final String ATTR_STANDARD_TOKEN_EXCHANGE_ENABLED = "standard.token.exchange.enabled";
    private static final String ATTR_STANDARD_TOKEN_EXCHANGE_ENABLE_REFRESH_REQUESTED_TOKEN_TYPE =
            "standard.token.exchange.enableRefreshRequestedTokenType";

    private static final String[] propertiesWithDependencies = new String[]{
            "authenticationFlowBindingOverrides",
            "authorizationSettings",
    };

    public static final String REALM_MANAGEMENT_CLIENT_ID = "realm-management";
    public static final String ADMIN_PERMISSIONS_CLIENT_ID = "admin-permissions";
    private static final String REALM_CLIENT_SUFFIX = KeycloakUtil.REALM_CLIENT_SUFFIX;

    private final ClientRepository clientRepository;
    private final ClientScopeRepository clientScopeRepository;
    private final AuthenticationFlowRepository authenticationFlowRepository;
    private final ImportConfigProperties importConfigProperties;
    private final StateService stateService;
    private final KeycloakProvider keycloakProvider;

    @Autowired
    public ClientImportService(
            ClientRepository clientRepository,
            ClientScopeRepository clientScopeRepository,
            AuthenticationFlowRepository authenticationFlowRepository,
            ImportConfigProperties importConfigProperties,
            StateService stateService,
            KeycloakProvider keycloakProvider) {
        this.clientRepository = clientRepository;
        this.clientScopeRepository = clientScopeRepository;
        this.authenticationFlowRepository = authenticationFlowRepository;
        this.importConfigProperties = importConfigProperties;
        this.stateService = stateService;
        this.keycloakProvider = keycloakProvider;
    }

    public void doImport(RealmImport realmImport) {
        List<ClientRepresentation> clients = realmImport.getClients();
        if (clients == null) {
            return;
        }

        if (importConfigProperties.getManaged().getClient() == FULL) {
            deleteClientsMissingInImport(realmImport, clients);
        }
        createOrUpdateClients(realmImport, clients);
    }

    public void doImportDependencies(RealmImport realmImport) {
        doImportDependencies(realmImport, null);
    }

    void doImportDependencies(RealmImport realmImport, DryRunPlan dryRunPlan) {
        List<ClientRepresentation> clients = realmImport.getClients();
        if (clients == null) {
            return;
        }

        updateClientAuthenticationFlowBindingOverrides(realmImport, clients, dryRunPlan);
    }

    private void createOrUpdateClients(
            RealmImport realmImport,
            List<ClientRepresentation> clients
    ) {
        Consumer<ClientRepresentation> loop = client -> createOrUpdateClient(realmImport, client);
        if (importConfigProperties.isParallel()) {
            ParallelUtil.forEach(clients, loop);
        } else {
            clients.forEach(loop);
        }
    }

    private void deleteClientsMissingInImport(
            RealmImport realmImport,
            List<ClientRepresentation> clients
    ) {
        Set<String> importedClients = clients.stream()
                .map(ClientRepresentation::getClientId)
                .collect(Collectors.toSet());

        boolean isState = importConfigProperties.getRemoteState().isEnabled();
        final List<String> stateClients = stateService.getClients();
        boolean isAdminRealm = isAdminRealm(realmImport.getRealm());

        List<ClientRepresentation> clientsToRemove = clientRepository.getAll(realmImport.getRealm())
                .stream()
                .filter(client -> !KeycloakUtil.isDefaultClient(client)
                        && !importedClients.contains(client.getClientId())
                        && (!isState || stateClients.contains(client.getClientId()))
                        && !isKeycloakInternalClient(isAdminRealm, client.getClientId())
                        && !isSystemManagedAdminPermissionsClient(realmImport, client)
                )
                .toList();

        for (ClientRepresentation clientToRemove : clientsToRemove) {
            logger.debug("Remove client '{}' in realm '{}'", clientToRemove.getClientId(), realmImport.getRealm());
            clientRepository.remove(realmImport.getRealm(), clientToRemove);
        }
    }

    private void createOrUpdateClient(
            RealmImport realmImport,
            ClientRepresentation client
    ) {
        String realmName = realmImport.getRealm();

        if (isSystemManagedAdminPermissionsClient(realmImport, client)) {
            logger.info("Skipping 'admin-permissions' client in realm '{}' - "
                    + "FGAP V2 is active (or enabled by 'adminPermissionsEnabled') and this client is system-managed by Keycloak. "
                    + "Remove it from your import configuration and use 'adminPermissionsEnabled: true' at realm level instead.",
                    realmName);
            return;
        }

        // https://github.com/keycloak/keycloak/blob/74695c02423345dab892a0808bf9203c3f92af7c/server-spi-private/src/main/java/org/keycloak/models/utils/RepresentationToModel.java#L2878-L2881
        if (importConfigProperties.isValidate()
                && client.getAuthorizationSettings() != null
                && !REALM_MANAGEMENT_CLIENT_ID.equals(client.getClientId())
                && !ADMIN_PERMISSIONS_CLIENT_ID.equals(client.getClientId())) {
            if (TRUE.equals(client.isBearerOnly()) || TRUE.equals(client.isPublicClient())) {
                throw new ImportProcessingException(
                        "Unsupported authorization settings for client '%s' in realm '%s': client must be confidential.",
                        getClientIdentifier(client), realmName
                );
            }

            if (!TRUE.equals(client.isServiceAccountsEnabled())) {
                throw new ImportProcessingException(
                        "Unsupported authorization settings for client '%s' in realm '%s': serviceAccountsEnabled must be 'true'.",
                        getClientIdentifier(client), realmName
                );
            }
        }

        Optional<ClientRepresentation> existingClient;
        if (client.getClientId() != null) {
            existingClient = clientRepository.searchByClientId(realmName, client.getClientId());
        } else if (client.getName() != null) {
            existingClient = clientRepository.searchByName(realmName, client.getName());
        } else {
            throw new ImportProcessingException("clients require client id or name.");
        }

        if (existingClient.isPresent()) {
            updateClientIfNeeded(realmName, client, existingClient.get());
        } else {
            // Don't create system clients - they should already exist
            if (REALM_MANAGEMENT_CLIENT_ID.equals(client.getClientId())
                    || ADMIN_PERMISSIONS_CLIENT_ID.equals(client.getClientId())
                    || (client.getClientId() == null && ADMIN_PERMISSIONS_CLIENT_ID.equals(client.getName()))) {
                throw new ImportProcessingException(
                        "Cannot create system client '%s' in realm '%s': System clients should be auto-created by Keycloak",
                        getClientIdentifier(client), realmName
                );
            }
            logger.debug("Create client '{}' in realm '{}'", getClientIdentifier(client), realmName);
            createClient(realmName, client);
        }
    }

    private void updateClientIfNeeded(
            String realmName,
            ClientRepresentation clientToUpdate,
            ClientRepresentation existingClient
    ) {
        String[] propertiesToIgnore = ArrayUtils.addAll(propertiesWithDependencies, "id", "access");

        prepareClientAttributesForImport(clientToUpdate, existingClient);
        validateStandardTokenExchangeAttributes(realmName, clientToUpdate);

        ClientRepresentation mergedClient = CloneUtil.patch(existingClient, clientToUpdate, propertiesToIgnore);
        String clientIdentifier = getClientIdentifier(clientToUpdate);

        if (!isClientEqual(realmName, existingClient, mergedClient)) {
            logger.debug("Update client '{}' in realm '{}'", clientIdentifier, realmName);
            if (!updateClient(realmName, mergedClient)) {
                return;
            }
            updateClientProtocolMappers(realmName, mergedClient, existingClient);
            updateClientDefaultOptionalClientScopes(realmName, mergedClient, existingClient);
        } else {
            logger.debug("No need to update client '{}' in realm '{}'", clientIdentifier, realmName);
        }
    }

    private void createClient(String realmName, ClientRepresentation client) {
        ClientRepresentation clientToImport = Objects.requireNonNull(CloneUtil.deepClone(
                client, ClientRepresentation.class, propertiesWithDependencies
        ));

        prepareClientAttributesForCreate(clientToImport);

        validateStandardTokenExchangeAttributes(realmName, clientToImport);

        clientRepository.create(realmName, clientToImport);
        stateService.addCreatedClient(client);
    }

    private void prepareClientAttributesForCreate(ClientRepresentation clientToImport) {
        Map<String, String> attributes = clientToImport.getAttributes();
        if (attributes == null) {
            return;
        }

        // Convenience: If refresh-token mode for standard token exchange is configured, enable standard token exchange.
        String refreshRequestedTokenType = attributes.get(ATTR_STANDARD_TOKEN_EXCHANGE_ENABLE_REFRESH_REQUESTED_TOKEN_TYPE);
        if (refreshRequestedTokenType != null && !refreshRequestedTokenType.isBlank()
                && !attributes.containsKey(ATTR_STANDARD_TOKEN_EXCHANGE_ENABLED)) {
            Map<String, String> patched = new HashMap<>(attributes);
            patched.put(ATTR_STANDARD_TOKEN_EXCHANGE_ENABLED, "true");
            clientToImport.setAttributes(patched);
        }
    }

    private void validateStandardTokenExchangeAttributes(String realmName, ClientRepresentation client) {
        Map<String, String> attributes = client.getAttributes();
        if (attributes == null) {
            return;
        }

        boolean standardTokenExchangeEnabled = Objects.equals("true", attributes.get(ATTR_STANDARD_TOKEN_EXCHANGE_ENABLED));
        String enableRefreshRequestedTokenType = attributes.get(ATTR_STANDARD_TOKEN_EXCHANGE_ENABLE_REFRESH_REQUESTED_TOKEN_TYPE);
        boolean hasRefreshRequestedTokenType = enableRefreshRequestedTokenType != null && !enableRefreshRequestedTokenType.isBlank();

        if (!standardTokenExchangeEnabled && !hasRefreshRequestedTokenType) {
            return;
        }

        boolean confidentialClient = !TRUE.equals(client.isPublicClient()) && !TRUE.equals(client.isBearerOnly());
        if (!confidentialClient) {
            throw new ImportProcessingException(
                    "Unsupported standard token exchange settings for client '%s' in realm '%s': client must be confidential.",
                    getClientIdentifier(client), realmName
            );
        }
    }

    private void prepareClientAttributesForImport(ClientRepresentation clientToUpdate, ClientRepresentation existingClient) {
        if (clientToUpdate.getAttributes() == null) {
            return;
        }

        Map<String, String> mergedAttributes = new HashMap<>();
        if (existingClient.getAttributes() != null) {
            mergedAttributes.putAll(existingClient.getAttributes());
        }
        mergedAttributes.putAll(clientToUpdate.getAttributes());

        // Convenience: If refresh-token mode for standard token exchange is configured, enable standard token exchange.
        String refreshRequestedTokenType = mergedAttributes.get(ATTR_STANDARD_TOKEN_EXCHANGE_ENABLE_REFRESH_REQUESTED_TOKEN_TYPE);
        if (refreshRequestedTokenType != null && !refreshRequestedTokenType.isBlank()
                && !mergedAttributes.containsKey(ATTR_STANDARD_TOKEN_EXCHANGE_ENABLED)) {
            mergedAttributes.put(ATTR_STANDARD_TOKEN_EXCHANGE_ENABLED, "true");
        }

        clientToUpdate.setAttributes(mergedAttributes);
    }

    private boolean isClientEqual(
            String realmName,
            ClientRepresentation existingClient,
            ClientRepresentation patchedClient
    ) {
        String[] propertiesToIgnore = ArrayUtils.addAll(
                propertiesWithDependencies, "id", "secret", "access", "protocolMappers", "defaultClientScopes", "optionalClientScopes"
        );

        if (!CloneUtil.deepEquals(existingClient, patchedClient, propertiesToIgnore)) {
            return false;
        }

        if (!CollectionUtil.collectionEquals(patchedClient.getDefaultClientScopes(), existingClient.getDefaultClientScopes())
                || !CollectionUtil.collectionEquals(patchedClient.getOptionalClientScopes(), existingClient.getOptionalClientScopes())) {
            return false;
        }

        boolean areProtocolMapperDifferent = !ProtocolMapperUtil.areProtocolMappersEqual(
                patchedClient.getProtocolMappers(),
                existingClient.getProtocolMappers()
        );

        if (areProtocolMapperDifferent) {
            return false;
        }

        String patchedClientSecret = patchedClient.getSecret();
        if (patchedClientSecret == null) {
            return true;
        }

        // Keycloak manages the secret of its internal clients itself and, since 26.8.0, lets no admin read it.
        String clientId = patchedClient.getClientId();
        if (mayBeKeycloakInternalClient(clientId) && isKeycloakInternalClient(isAdminRealm(realmName), clientId)) {
            logger.debug("Skip secret comparison for Keycloak internal client '{}' in realm '{}'", clientId, realmName);
            return true;
        }

        String clientSecret = clientRepository.getClientSecret(realmName, clientId);
        return Objects.equals(clientSecret, patchedClientSecret);
    }

    /**
     * Mirrors Keycloak's {@code AdminPermissions#isInternalClient}: the {@code <realm>-realm} clients of the server's
     * admin realm, and {@code realm-management} in every other realm.
     */
    private static boolean isKeycloakInternalClient(boolean isAdminRealm, String clientId) {
        if (clientId == null) {
            return false;
        }
        return isAdminRealm
                ? clientId.endsWith(REALM_CLIENT_SUFFIX)
                : REALM_MANAGEMENT_CLIENT_ID.equals(clientId);
    }

    private static boolean mayBeKeycloakInternalClient(String clientId) {
        return REALM_MANAGEMENT_CLIENT_ID.equals(clientId) || (clientId != null && clientId.endsWith(REALM_CLIENT_SUFFIX));
    }

    private boolean isAdminRealm(String realmName) {
        ClientRepresentation ownRealmClient = clientRepository
                .searchByClientId(realmName, realmName + REALM_CLIENT_SUFFIX)
                .orElse(null);
        return KeycloakUtil.isAdminRealm(realmName, ownRealmClient);
    }

    /**
     * @return {@code false} if Keycloak refused to update the system client {@code realm-management},
     *         in which case its protocol mappers and client scopes must not be updated either
     */
    private boolean updateClient(
            String realmName,
            ClientRepresentation patchedClient
    ) {
        try {
            clientRepository.update(realmName, patchedClient);
            return true;
        } catch (WebApplicationException error) {
            int status = -1;
            try {
                status = error.getResponse() != null ? error.getResponse().getStatus() : -1;
            } catch (Exception e) {
                logger.debug("Unable to get response status from WebApplicationException", e);
            }

            // FGAP V2: admin-permissions client may return 400 when server-managed. Swallow as defensive fallback.
            if (status == 400 && ADMIN_PERMISSIONS_CLIENT_ID.equals(patchedClient.getClientId())) {
                logger.debug("Skipping update for 'admin-permissions' client in realm '{}' - FGAP V2 manages this client internally", realmName);
                return true;
            }

            // Keycloak 26.8.2+ answers 403 to every update of the system-managed 'admin-permissions' client (FGAP V2).
            // Reached only when FGAP V2 could not be detected (for example keycloak.skip-server-info=true).
            if (status == 403 && ADMIN_PERMISSIONS_CLIENT_ID.equals(patchedClient.getClientId())) {
                logger.warn("Keycloak does not allow updating the system client '{}' in realm '{}'; "
                        + "skipping its client properties, protocol mappers and client scopes.", ADMIN_PERMISSIONS_CLIENT_ID, realmName);
                return false;
            }

            // Keycloak 26.6.4+ treats 'realm-management' as an internal client and answers 403 to every update of it,
            // its roles and its protocol mappers (keycloak/keycloak#49427). Its authorization settings are imported
            // through the authz endpoints, which are still allowed, so skip only the client-level update.
            if (status == 403 && REALM_MANAGEMENT_CLIENT_ID.equals(patchedClient.getClientId())) {
                logger.warn("Keycloak does not allow updating the system client '{}' in realm '{}'; "
                        + "skipping its client properties, protocol mappers and client scopes. "
                        + "Authorization settings are still imported.", REALM_MANAGEMENT_CLIENT_ID, realmName);
                return false;
            }

            String errorMessage = ResponseUtil.getErrorMessage(error);
            throw new ImportProcessingException(
                    String.format("Cannot update client '%s' in realm '%s': %s",
                            getClientIdentifier(patchedClient), realmName, errorMessage
                    ),
                    error
            );
        }
    }

    /**
     * FGAP V2 manages 'admin-permissions' itself. 'adminPermissionsEnabled: true' in the import marks the realm as FGAP V2
     * even when the server info cannot be read; the name only identifies the client when no clientId is given.
     */
    private boolean isSystemManagedAdminPermissionsClient(RealmImport realmImport, ClientRepresentation client) {
        boolean isAdminPermissionsClient = ADMIN_PERMISSIONS_CLIENT_ID.equals(client.getClientId())
                || (client.getClientId() == null && ADMIN_PERMISSIONS_CLIENT_ID.equals(client.getName()));
        return isAdminPermissionsClient
                && (TRUE.equals(realmImport.getAdminPermissionsEnabled()) || keycloakProvider.isFgapV2Active());
    }

    private void updateClientAuthenticationFlowBindingOverrides(
            RealmImport realmImport,
            List<ClientRepresentation> clients,
            DryRunPlan dryRunPlan
    ) {
        String realmName = realmImport.getRealm();

        for (ClientRepresentation client : clients) {
            // Keycloak 26.8.2+ answers 403 (before: 400) to any update of the system-managed client
            if (isSystemManagedAdminPermissionsClient(realmImport, client)) {
                continue;
            }

            Map<String, String> overrides = client.getAuthenticationFlowBindingOverrides();
            if (dryRunPlan != null && (overrides == null || overrides.isEmpty())
                    && dryRunPlan.hasClientCreation(realmName, client.getClientId())) {
                continue;
            }
            ClientRepresentation existingClient = getExistingClient(realmName, client);

            updateAuthenticationFlowBindingOverrides(realmName, existingClient, overrides);
        }
    }

    private void updateAuthenticationFlowBindingOverrides(
            String realmName,
            ClientRepresentation existingClient,
            Map<String, String> authenticationFlowBindingOverrides
    ) {
        // A missing map and an empty map both mean "no overrides". Treating them as different would update clients
        // that Keycloak does not allow to change, such as its internal clients, with HTTP 403.
        boolean isEqual = Objects.equals(
                Objects.requireNonNullElse(authenticationFlowBindingOverrides, Map.of()),
                Objects.requireNonNullElse(existingClient.getAuthenticationFlowBindingOverrides(), Map.of())
        );

        if (isEqual) return;

        Map<String, String> authFlowUpdates = new HashMap<>(existingClient.getAuthenticationFlowBindingOverrides());

        // Be sure that all existing values will be cleared
        // See: https://github.com/keycloak/keycloak/blob/790b549cf99dbbba109e145654ee4a4cd1a047c9/server-spi-private/src/main/java/org/keycloak/models/utils/RepresentationToModel.java#L1516
        authFlowUpdates.replaceAll((k, v) -> v = null);

        // Compute new values
        if (authenticationFlowBindingOverrides != null) {
            for (Map.Entry<String, String> override : authenticationFlowBindingOverrides.entrySet()) {
                if (
                        override.getValue() == null || override.getValue().isEmpty()
                                || authenticationFlowRepository.exists(realmName, override.getValue())
                ) {
                    authFlowUpdates.put(override.getKey(), override.getValue());
                } else {
                    String flowId = authenticationFlowRepository.getByAlias(realmName, override.getValue()).getId();
                    authFlowUpdates.put(override.getKey(), flowId);
                }
            }
        }

        existingClient.setAuthenticationFlowBindingOverrides(authFlowUpdates);
        updateClient(realmName, existingClient);
    }

    private void updateClientDefaultOptionalClientScopes(
            String realmName,
            ClientRepresentation client,
            ClientRepresentation existingClient
    ) {
        if (client.getDefaultClientScopes() == null && client.getOptionalClientScopes() == null) {
            return;
        }
        final List<String> defaultClientScopeNamesToAdd = ClientScopeUtil
                .estimateClientScopesToAdd(client.getDefaultClientScopes(), existingClient.getDefaultClientScopes());
        final List<String> defaultClientScopeNamesToRemove = ClientScopeUtil
                .estimateClientScopesToRemove(client.getDefaultClientScopes(), existingClient.getDefaultClientScopes());


        final List<String> optionalClientScopeNamesToAdd = ClientScopeUtil
                .estimateClientScopesToAdd(client.getOptionalClientScopes(), existingClient.getOptionalClientScopes());
        final List<String> optionalClientScopeNamesToRemove = ClientScopeUtil
                .estimateClientScopesToRemove(client.getOptionalClientScopes(), existingClient.getOptionalClientScopes());

        if (!defaultClientScopeNamesToRemove.isEmpty()) {
            logger.debug("Remove default client scopes '{}' for client '{}' in realm '{}'",
                    defaultClientScopeNamesToRemove, client.getClientId(), realmName);

            List<ClientScopeRepresentation> defaultClientScopesToRemove = clientScopeRepository
                    .getListByNames(realmName, defaultClientScopeNamesToRemove);

            clientRepository.removeDefaultClientScopes(realmName, client.getClientId(), defaultClientScopesToRemove);
        }

        if (!optionalClientScopeNamesToRemove.isEmpty()) {
            logger.debug("Remove optional client scopes '{}' for client '{}' in realm '{}'",
                    optionalClientScopeNamesToRemove, client.getClientId(), realmName);

            List<ClientScopeRepresentation> optionalClientScopesToRemove = clientScopeRepository
                    .getListByNames(realmName, optionalClientScopeNamesToRemove);

            clientRepository.removeOptionalClientScopes(realmName, client.getClientId(), optionalClientScopesToRemove);
        }


        if (!defaultClientScopeNamesToAdd.isEmpty()) {
            logger.debug("Add default client scopes '{}' for client '{}' in realm '{}'",
                    defaultClientScopeNamesToAdd, client.getClientId(), realmName);

            List<ClientScopeRepresentation> defaultClientScopesToAdd = clientScopeRepository
                    .getListByNames(realmName, defaultClientScopeNamesToAdd);

            clientRepository.addDefaultClientScopes(realmName, client.getClientId(), defaultClientScopesToAdd);
        }

        if (!optionalClientScopeNamesToAdd.isEmpty()) {
            logger.debug("Add optional client scopes '{}' for client '{}' in realm '{}'",
                    optionalClientScopeNamesToAdd, client.getClientId(), realmName);

            List<ClientScopeRepresentation> optionalClientScopesToAdd = clientScopeRepository
                    .getListByNames(realmName, optionalClientScopeNamesToAdd);

            clientRepository.addOptionalClientScopes(realmName, client.getClientId(), optionalClientScopesToAdd);
        }
    }

    private void updateClientProtocolMappers(
            String realmName,
            ClientRepresentation client,
            ClientRepresentation existingClient
    ) {
        List<ProtocolMapperRepresentation> protocolMappers = client.getProtocolMappers();
        if (protocolMappers == null) {
            return;
        }

        List<ProtocolMapperRepresentation> existingProtocolMappers = clientRepository
                .getProtocolMappers(realmName, existingClient.getClientId());

        List<ProtocolMapperRepresentation> protocolMappersToAdd = ProtocolMapperUtil
                .estimateProtocolMappersToAdd(protocolMappers, existingProtocolMappers);
        List<ProtocolMapperRepresentation> protocolMappersToRemove = ProtocolMapperUtil
                .estimateProtocolMappersToRemove(protocolMappers, existingProtocolMappers);
        List<ProtocolMapperRepresentation> protocolMappersToUpdate = ProtocolMapperUtil
                .estimateProtocolMappersToUpdate(protocolMappers, existingProtocolMappers);

        clientRepository.addProtocolMappers(realmName, client.getClientId(), protocolMappersToAdd);
        clientRepository.removeProtocolMappers(realmName, client.getClientId(), protocolMappersToRemove);
        clientRepository.updateProtocolMappers(realmName, client.getClientId(), protocolMappersToUpdate);
    }

    private String getClientIdentifier(ClientRepresentation client) {
        return client.getName() != null && !KeycloakUtil.isDefaultClient(client) ? client.getName() : client.getClientId();
    }

    private ClientRepresentation getExistingClient(String realmName, ClientRepresentation client) {
        if (client.getClientId() != null) {
            return clientRepository.getByClientId(realmName, client.getClientId());
        } else if (client.getName() != null) {
            return clientRepository.getByName(realmName, client.getName());
        } else {
            throw new ImportProcessingException("clients require client id or name.");
        }
    }
}
