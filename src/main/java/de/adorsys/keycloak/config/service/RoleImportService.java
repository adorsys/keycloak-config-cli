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
import de.adorsys.keycloak.config.repository.ClientRepository;
import de.adorsys.keycloak.config.repository.RoleRepository;
import de.adorsys.keycloak.config.service.role.ProtectedRoleResolver;
import de.adorsys.keycloak.config.service.rolecomposites.client.ClientRoleCompositeImportService;
import de.adorsys.keycloak.config.service.rolecomposites.realm.RealmRoleCompositeImportService;
import de.adorsys.keycloak.config.service.state.StateService;
import de.adorsys.keycloak.config.util.CloneUtil;
import de.adorsys.keycloak.config.util.KeycloakUtil;
import de.adorsys.keycloak.config.util.ParallelUtil;
import org.apache.commons.lang3.ArrayUtils;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.RolesRepresentation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Service
@ConditionalOnProperty(prefix = "run", name = "operation", havingValue = "IMPORT", matchIfMissing = true)
public class RoleImportService {
    private static final Logger logger = LoggerFactory.getLogger(RoleImportService.class);
    private static final String[] propertiesWithDependencies = new String[]{
            "composites",
    };
    private static final String[] propertiesToIgnoreOnUpdate = ArrayUtils.addAll(propertiesWithDependencies, "id", "containerId");

    private final RealmRoleCompositeImportService realmRoleCompositeImport;
    private final ClientRoleCompositeImportService clientRoleCompositeImport;

    private final RoleRepository roleRepository;
    private final ClientRepository clientRepository;
    private final ImportConfigProperties importConfigProperties;
    private final StateService stateService;
    private final ProtectedRoleResolver protectedRoleResolver;

    @Autowired
    public RoleImportService(
            RealmRoleCompositeImportService realmRoleCompositeImportService,
            ClientRoleCompositeImportService clientRoleCompositeImportService,
            RoleRepository roleRepository,
            ClientRepository clientRepository,
            ImportConfigProperties importConfigProperties, StateService stateService,
            ProtectedRoleResolver protectedRoleResolver) {
        this.realmRoleCompositeImport = realmRoleCompositeImportService;
        this.clientRoleCompositeImport = clientRoleCompositeImportService;
        this.roleRepository = roleRepository;
        this.clientRepository = clientRepository;
        this.importConfigProperties = importConfigProperties;
        this.stateService = stateService;
        this.protectedRoleResolver = protectedRoleResolver;
    }

    public void doImport(RealmImport realmImport) {
        RolesRepresentation roles = realmImport.getRoles();
        if (roles == null) return;

        String realmName = realmImport.getRealm();

        boolean realmRoleInImport = roles.getRealm() != null;
        boolean clientRoleInImport = roles.getClient() != null;

        List<RoleRepresentation> existingRealmRoles = null;
        Map<String, List<RoleRepresentation>> existingClientRoles = null;
        boolean adminRealm = false;

        if (realmRoleInImport) {
            existingRealmRoles = roleRepository.getRealmRoles(realmName);
            adminRealm = isAdminRealm(realmName);
        }
        if (clientRoleInImport) {
            existingClientRoles = roleRepository.getClientRoles(realmName);
        }

        if (importConfigProperties.getManaged().getRole() == ImportConfigProperties.ImportManagedProperties.ImportManagedPropertiesValues.FULL) {
            if (realmRoleInImport) {
                deleteRealmRolesMissingInImport(realmName, adminRealm, roles.getRealm(), existingRealmRoles);
            }
            if (clientRoleInImport) {
                deleteClientRolesMissingInImport(realmName, roles.getClient(), existingClientRoles);
            }
        }


        if (realmRoleInImport) {
            createOrUpdateRealmRoles(realmName, adminRealm, roles.getRealm(), existingRealmRoles);
        }
        if (clientRoleInImport) {
            createOrUpdateClientRoles(realmName, roles.getClient(), existingClientRoles);
        }


        if (realmRoleInImport) {
            List<RoleRepresentation> unprotectedRoles = protectedRoleResolver.filterUnprotectedRealmRoles(adminRealm, roles.getRealm());
            if (importConfigProperties.isDryRun()) {
                Set<String> existingRoleNames = existingRealmRoles.stream().map(RoleRepresentation::getName).collect(Collectors.toSet());
                // New roles without composites have no associations to check against the server.
                unprotectedRoles = unprotectedRoles.stream()
                        .filter(role -> role.getComposites() != null || existingRoleNames.contains(role.getName()))
                        .toList();
            }
            realmRoleCompositeImport.update(realmName, unprotectedRoles);
        }
        if (clientRoleInImport) {
            clientRoleCompositeImport.update(realmName, protectedRoleResolver.filterUnprotectedClientRoles(roles.getClient()));
        }
    }

    private boolean isAdminRealm(String realmName) {
        ClientRepresentation ownRealmClient = clientRepository
                .searchByClientId(realmName, realmName + KeycloakUtil.REALM_CLIENT_SUFFIX)
                .orElse(null);
        return KeycloakUtil.isAdminRealm(realmName, ownRealmClient);
    }

    private void createOrUpdateRealmRoles(
            String realmName,
            boolean adminRealm,
            List<RoleRepresentation> rolesToImport,
            List<RoleRepresentation> existingRealmRoles
    ) {
        Consumer<RoleRepresentation> loop = role -> createOrUpdateRealmRole(realmName, adminRealm, role, existingRealmRoles);
        if (importConfigProperties.isParallel()) {
            ParallelUtil.forEach(rolesToImport, loop);
        } else {
            rolesToImport.forEach(loop);
        }
    }

    private void createOrUpdateRealmRole(
            String realmName,
            boolean adminRealm,
            RoleRepresentation roleToImport,
            List<RoleRepresentation> existingRoles
    ) {
        String roleName = roleToImport.getName();

        RoleRepresentation existingRole = existingRoles.stream()
                .filter(r -> Objects.equals(r.getName(), roleToImport.getName()))
                .findFirst().orElse(null);

        if (existingRole != null) {
            if (protectedRoleResolver.isRealmRoleProtected(adminRealm, roleName)) {
                logProtectedRoleSkip("update", "updates", roleName, null, realmName);
                return;
            }
            updateRoleIfNeeded(realmName, existingRole, roleToImport);
        } else {
            createRole(realmName, roleToImport, roleName);
        }
    }

    private void createRole(String realmName, RoleRepresentation roleToImport, String roleName) {
        logger.debug("Create realm-level role '{}' in realm '{}'", roleName, realmName);
        RoleRepresentation roleToImportWithoutDependencies = CloneUtil.deepClone(
                roleToImport, RoleRepresentation.class, propertiesWithDependencies
        );

        roleRepository.createRealmRole(realmName, roleToImportWithoutDependencies);
        stateService.addCreatedRealmRole(roleName);
    }

    private void createOrUpdateClientRoles(
            String realmName,
            Map<String, List<RoleRepresentation>> rolesToImport,
            Map<String, List<RoleRepresentation>> existingRoles
    ) {
        for (Map.Entry<String, List<RoleRepresentation>> client : rolesToImport.entrySet()) {
            String clientId = client.getKey();
            List<RoleRepresentation> clientRoles = client.getValue();

            for (RoleRepresentation role : clientRoles) {
                createOrUpdateClientRole(realmName, clientId, role, existingRoles);
            }
        }
    }

    private void createOrUpdateClientRole(
            String realmName,
            String clientId,
            RoleRepresentation roleToImport,
            Map<String, List<RoleRepresentation>> existingRoles
    ) {
        String roleName = roleToImport.getName();

        if (!existingRoles.containsKey(clientId)) {
            throw new ImportProcessingException(String.format(
                    "Can't create role '%s' for non existing client '%s' in realm '%s'!",
                    roleName, clientId, realmName
            ));
        }

        RoleRepresentation existingClientRole = existingRoles.get(clientId).stream()
                .filter(r -> Objects.equals(r.getName(), roleToImport.getName()))
                .findFirst().orElse(null);

        if (existingClientRole != null) {
            if (protectedRoleResolver.isClientRoleProtected(clientId, roleName)) {
                logProtectedRoleSkip("update", "updates", roleName, clientId, realmName);
                return;
            }
            updateClientRoleIfNecessary(realmName, clientId, existingClientRole, roleToImport);
        } else {
            createClientRole(realmName, clientId, roleToImport, roleName);
        }
    }

    private void createClientRole(String realmName, String clientId, RoleRepresentation roleToImport, String roleName) {
        logger.debug("Create client-level role '{}' for client '{}' in realm '{}'", roleName, clientId, realmName);
        RoleRepresentation roleToImportWithoutDependencies = CloneUtil.deepClone(
                roleToImport, RoleRepresentation.class, propertiesWithDependencies
        );
        roleRepository.createClientRole(realmName, clientId, roleToImportWithoutDependencies);
        stateService.addCreatedClientRole(clientId, roleName);
    }

    private void updateRoleIfNeeded(
            String realmName,
            RoleRepresentation existingRole,
            RoleRepresentation roleToImport
    ) {
        String roleName = roleToImport.getName();
        RoleRepresentation patchedRole = CloneUtil.patch(existingRole, roleToImport, propertiesToIgnoreOnUpdate);
        if (roleToImport.getAttributes() != null) {
            patchedRole.setAttributes(roleToImport.getAttributes());
        }

        if (!CloneUtil.deepEquals(existingRole, patchedRole, propertiesToIgnoreOnUpdate)) {
            logger.debug("Update realm-level role '{}' in realm '{}'", roleName, realmName);
            roleRepository.updateRealmRole(realmName, patchedRole);
        } else {
            logger.debug("No need to update realm-level '{}' in realm '{}'", roleName, realmName);
        }
    }

    private void updateClientRoleIfNecessary(
            String realmName,
            String clientId,
            RoleRepresentation existingRole,
            RoleRepresentation roleToImport
    ) {
        RoleRepresentation patchedRole = CloneUtil.patch(existingRole, roleToImport, propertiesToIgnoreOnUpdate);
        String roleName = existingRole.getName();

        if (CloneUtil.deepEquals(existingRole, patchedRole, propertiesToIgnoreOnUpdate)) {
            logger.debug("No need to update client-level role '{}' for client '{}' in realm '{}'", roleName, clientId, realmName);
        } else {
            logger.debug("Update client-level role '{}' for client '{}' in realm '{}'", roleName, clientId, realmName);
            roleRepository.updateClientRole(realmName, clientId, patchedRole);
        }
    }

    private void deleteRealmRolesMissingInImport(
            String realmName,
            boolean adminRealm,
            List<RoleRepresentation> importedRoles,
            List<RoleRepresentation> existingRoles
    ) {
        if (importConfigProperties.getRemoteState().isEnabled()) {
            List<String> realmRolesInState = stateService.getRealmRoles();

            // ignore all object there are not in state
            existingRoles = existingRoles.stream()
                    .filter(role -> realmRolesInState.contains(role.getName()))
                    .toList();
        }

        Set<String> importedRealmRoles = importedRoles.stream()
                .map(RoleRepresentation::getName)
                .collect(Collectors.toSet());

        for (RoleRepresentation existingRole : existingRoles) {
            deleteRealmRoleIfNotProtected(realmName, adminRealm, existingRole, importedRealmRoles);
        }
    }

    private void deleteRealmRoleIfNotProtected(
            String realmName,
            boolean adminRealm,
            RoleRepresentation existingRole,
            Set<String> importedRealmRoles
    ) {
        if (KeycloakUtil.isDefaultRole(existingRole) || importedRealmRoles.contains(existingRole.getName())) {
            return;
        }

        if (protectedRoleResolver.isRealmRoleProtected(adminRealm, existingRole.getName())) {
            logProtectedRoleSkip("delete", "deletion", existingRole.getName(), null, realmName);
            return;
        }

        logger.debug("Delete realm-level role '{}' in realm '{}'", existingRole.getName(), realmName);
        roleRepository.deleteRealmRole(realmName, existingRole);
    }

    private void deleteClientRolesMissingInImport(
            String realmName,
            Map<String, List<RoleRepresentation>> importedClientsRoles,
            Map<String, List<RoleRepresentation>> existingRoles
    ) {
        for (Map.Entry<String, List<RoleRepresentation>> client : existingRoles.entrySet()) {
            List<RoleRepresentation> managedRoles = getManagedClientRoles(client.getKey(), client.getValue());

            Set<String> importedClientRoles = importedClientsRoles.containsKey(client.getKey())
                    ? importedClientsRoles.get(client.getKey()).stream()
                    .map(RoleRepresentation::getName)
                    .collect(Collectors.toSet())
                    : null;

            for (RoleRepresentation role : managedRoles) {
                deleteClientRoleIfNotProtected(realmName, client.getKey(), role, importedClientRoles);
            }
        }
    }

    private void deleteClientRoleIfNotProtected(
            String realmName,
            String clientId,
            RoleRepresentation role,
            Set<String> importedClientRoles
    ) {
        boolean neededToDelete = (importedClientRoles == null || !importedClientRoles.contains(role.getName()))
                && !KeycloakUtil.isDefaultRole(role);
        if (!neededToDelete) {
            return;
        }

        if (protectedRoleResolver.isClientRoleProtected(clientId, role.getName())) {
            logProtectedRoleSkip("delete", "deletion", role.getName(), clientId, realmName);
            return;
        }

        logger.debug("Delete client-level role '{}' for client '{}' in realm '{}'",
                role.getName(), clientId, realmName);
        roleRepository.deleteClientRole(realmName, clientId, role);
    }

    private void logProtectedRoleSkip(String action, String allowedAction, String roleName, String clientId, String realmName) {
        String propertyKey = clientId == null ? "realm-roles" : "client-roles";
        if (clientId == null) {
            logger.info("Skipping {} of realm-level role '{}' in realm '{}' - "
                    + "this role is protected. Remove it from 'import.protected-roles.{}' "
                    + "or switch 'import.protected-roles.mode' to REPLACE with an empty list to allow {}.",
                    action, roleName, realmName, propertyKey, allowedAction);
        } else {
            logger.info("Skipping {} of client-level role '{}' for client '{}' in realm '{}' - "
                    + "this role is protected. Remove it from 'import.protected-roles.{}' "
                    + "or switch 'import.protected-roles.mode' to REPLACE with an empty list to allow {}.",
                    action, roleName, clientId, realmName, propertyKey, allowedAction);
        }
    }

    private List<RoleRepresentation> getManagedClientRoles(String client, List<RoleRepresentation> existingRoles) {
        if (importConfigProperties.getRemoteState().isEnabled()) {
            List<String> clientRolesInState = stateService.getClientRoles(client);
            // ignore all object there are not in state
            return existingRoles.stream()
                    .filter(role -> clientRolesInState.contains(role.getName()))
                    .toList();
        } else {
            return existingRoles;
        }
    }
}
