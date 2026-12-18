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
import de.adorsys.keycloak.config.exception.InvalidImportException;
import de.adorsys.keycloak.config.model.RealmImport;
import de.adorsys.keycloak.config.properties.ImportConfigProperties;
import de.adorsys.keycloak.config.repository.ClientRepository;
import de.adorsys.keycloak.config.repository.GroupRepository;
import de.adorsys.keycloak.config.repository.RealmRepository;
import de.adorsys.keycloak.config.repository.RoleRepository;
import de.adorsys.keycloak.config.repository.UserRepository;
import de.adorsys.keycloak.config.util.CloneUtil;
import de.adorsys.keycloak.config.util.KeycloakUtil;
import de.adorsys.keycloak.config.util.ParallelUtil;
import de.adorsys.keycloak.config.util.ResponseUtil;
import org.keycloak.representations.idm.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;

@Service
@ConditionalOnProperty(prefix = "run", name = "operation", havingValue = "IMPORT", matchIfMissing = true)
public class UserImportService {
    private static final Logger logger = LoggerFactory.getLogger(UserImportService.class);

    private static final String[] ALWAYS_IGNORED_PROPERTIES_FOR_UPDATE = {"realmRoles", "clientRoles", "serviceAccountClientId", "attributes"};
    private static final String USER_LABEL_FOR_INITIAL_CREDENTIAL = "initial";

    private final RealmRepository realmRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final GroupRepository groupRepository;
    private final ClientRepository clientRepository;

    private final ImportConfigProperties importConfigProperties;

    public UserImportService(
            RealmRepository realmRepository, UserRepository userRepository,
            RoleRepository roleRepository,
            GroupRepository groupRepository,
            ClientRepository clientRepository, ImportConfigProperties importConfigProperties
    ) {
        this.realmRepository = realmRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.groupRepository = groupRepository;
        this.clientRepository = clientRepository;
        this.importConfigProperties = importConfigProperties;
    }

    private boolean isMergeRolesEnabled() {
        ImportConfigProperties.ImportUsersProperties users = importConfigProperties.getUsers();
        return users != null && users.isMergeRoles();
    }

    private boolean isMergeGroupsEnabled() {
        ImportConfigProperties.ImportUsersProperties users = importConfigProperties.getUsers();
        return users != null && users.isMergeGroups();
    }

    public void doImport(RealmImport realmImport) {
        List<UserRepresentation> users = realmImport.getUsers();

        if (users == null) {
            return;
        }

        if (users.isEmpty()) {
            logger.warn("Purging users isn't supported in keycloak-config-cli!");
            return;
        }

        Set<String> importedUsernames = collectImportedUsernames(users);
        Consumer<UserRepresentation> loop = user -> importUser(realmImport.getRealm(), user, importedUsernames);
        if (importConfigProperties.isParallel()) {
            ParallelUtil.forEach(users, loop);
        } else {
            users.forEach(loop);
        }
    }

    private void importUser(String realmName, UserRepresentation user, Set<String> importedUsernames) {
        UserImport userImport = new UserImport(realmName, user, importedUsernames);
        userImport.importUser();
    }

    /**
     * Usernames declared in this import. With email-as-username enabled the username may be omitted
     * and is derived from the email, so the email is used as username in that case.
     */
    private static Set<String> collectImportedUsernames(List<UserRepresentation> users) {
        Set<String> usernames = new HashSet<>();
        for (UserRepresentation user : users) {
            String username = user.getUsername() != null ? user.getUsername() : user.getEmail();
            if (username != null) {
                usernames.add(normalizeUsername(username));
            }
        }
        return Collections.unmodifiableSet(usernames);
    }

    // Keycloak stores usernames in lower case
    private static String normalizeUsername(String username) {
        return username.toLowerCase(Locale.ROOT);
    }

    private class UserImport {
        private final String realmName;
        private final UserRepresentation userToImport;
        private final Set<String> importedUsernames;

        private UserImport(String realmName, UserRepresentation userToImport, Set<String> importedUsernames) {
            this.realmName = realmName;
            this.userToImport = userToImport;
            this.importedUsernames = importedUsernames;
        }

        public void importUser() {
            RealmRepresentation realm = realmRepository.get(realmName);

            if (
                    // The service accounts shall not be taken into account
                    !StringUtils.hasLength(userToImport.getServiceAccountClientId())
                            && Boolean.TRUE.equals(realm.isRegistrationEmailAsUsername())
            ) {
                if (
                        userToImport.getUsername() != null
                                && !Objects.equals(userToImport.getUsername(), userToImport.getEmail())
                ) {
                    String errorMessage = String.format(
                            "Invalid user '%s' in realm '%s': username (%s) and email (%s) "
                                     + "is different while 'email as username' is enabled on realm.",
                            userToImport.getUsername(), realmName, userToImport.getUsername(), userToImport.getEmail());
                    throw new InvalidImportException(errorMessage);
                }

                userToImport.setUsername(userToImport.getEmail());
            }

            Optional<UserRepresentation> maybeUser = userRepository.search(realmName, userToImport.getUsername());

            if (maybeUser.isEmpty() && userToImport.getEmail() != null && canIdentifyUserByEmail(realm)) {
                maybeUser = userRepository.searchByAttributes(realmName, userToImport.getEmail(), userToImport.getFirstName(),
                                userToImport.getLastName())
                        .filter(this::isNotAnotherImportedUser);
            }

            if (maybeUser.isPresent()) {
                updateUser(maybeUser.get());
            } else {
                logger.debug("Create user '{}' in realm '{}'", userToImport.getUsername(), realmName);
                try {
                    userRepository.create(realmName, userToImport);
                } catch (BadRequestException e) {
                    String errorMessage = ResponseUtil.getErrorMessage(e);

                    if (isPasswordHistoryViolation(errorMessage)) {
                        logger.warn("Password policy violation detected for user '{}' in realm '{}'. Attempting to create without password...",
                                userToImport.getUsername(), realmName);

                        removePasswordFromCredentials(userToImport);

                        try {
                            userRepository.create(realmName, userToImport);
                            logger.info("Successfully created user '{}' in realm '{}'. WARNING: Password was NOT set due to policy violation.",
                                    userToImport.getUsername(), realmName);
                        } catch (Exception inner) {
                            logger.error("Failed to create user '{}' in realm '{}' even after removing password.",
                                    userToImport.getUsername(), realmName, inner);
                            throw inner;
                        }
                    } else {
                        throw e;
                    }
                }
            }

            handleRealmRoles();
            handleClientRoles();
            handleGroups();
        }

        /*
         * The email/name lookup exists to detect a renamed user (#1204). It is only reliable when an email
         * identifies a single user: with 'duplicateEmailsAllowed' several users may share it, and matching
         * one of them would rename that user instead of creating a new one (#1858).
         */
        private boolean canIdentifyUserByEmail(RealmRepresentation realm) {
            return !Boolean.TRUE.equals(realm.isDuplicateEmailsAllowed());
        }

        /*
         * A user that is itself declared in this import is never the previous identity of another
         * imported user, so it must not be matched (and renamed) via the email/name lookup.
         */
        private boolean isNotAnotherImportedUser(UserRepresentation foundUser) {
            String foundUsername = foundUser.getUsername();
            if (foundUsername == null || !importedUsernames.contains(normalizeUsername(foundUsername))) {
                return true;
            }
            logger.debug("User '{}' in realm '{}' matches email of user '{}' but is declared in the import itself, "
                    + "creating '{}' as a separate user", foundUsername, realmName, userToImport.getUsername(),
                    userToImport.getUsername());
            return false;
        }

        private void updateUser(UserRepresentation existingUser) {
            UserRepresentation patchedUser = CloneUtil
                    .patch(existingUser, userToImport, getIgnoredPropertiesForUpdate());
            // An id in the import, for example from a realm export of another instance, must not replace the id
            // of the user matched on this server: the update goes to that user.
            patchedUser.setId(existingUser.getId());

            if (importConfigProperties.getBehaviors().isSkipAttributesForFederatedUser() && patchedUser.getFederationLink() != null) {
                patchedUser.setAttributes(null);
            } else if (userToImport.getAttributes() != null) {
                patchedUser.setAttributes(userToImport.getAttributes());
            }

            boolean hasPasswordUpdate = false;
            if (patchedUser.getCredentials() != null) {
                // do not override password, if userLabel is set "initial"
                List<CredentialRepresentation> userCredentials = patchedUser.getCredentials().stream()
                        .filter(credentialRepresentation -> !Objects.equals(
                                credentialRepresentation.getUserLabel(), USER_LABEL_FOR_INITIAL_CREDENTIAL
                        ))
                        .collect(Collectors.toList());
                patchedUser.setCredentials(userCredentials.isEmpty() ? null : userCredentials);

                hasPasswordUpdate = userCredentials.stream()
                        .anyMatch(cred -> CredentialRepresentation.PASSWORD.equals(cred.getType()));
            }

            if (!CloneUtil.deepEquals(existingUser, patchedUser, "access")) {
                logger.debug("Update user '{}' in realm '{}'", userToImport.getUsername(), realmName);
                try {
                    userRepository.updateUser(realmName, patchedUser);
                } catch (BadRequestException e) {
                    if (hasPasswordUpdate) {
                        tryToUpdateUserWithoutPassword(e, patchedUser);
                    } else {
                        throw e;
                    }
                }
            } else {
                logger.debug("No need to update user '{}' in realm '{}'", userToImport.getUsername(), realmName);
            }
        }

        private void tryToUpdateUserWithoutPassword(BadRequestException e, UserRepresentation patchedUser) {
            String errorMessage = ResponseUtil.getErrorMessage(e);

            if (isPasswordHistoryViolation(errorMessage)) {
                logger.warn("Password policy violation detected for user '{}' in realm '{}'. "
                                + "Attempting to update without changing the password...",
                        userToImport.getUsername(), realmName);

                removePasswordFromCredentials(patchedUser);

                try {
                    userRepository.updateUser(realmName, patchedUser);
                    logger.info("Successfully updated user '{}' in realm '{}'. "
                                    + "WARNING: Password was NOT updated due to policy violation, but all other attributes were applied.",
                            userToImport.getUsername(), realmName);
                } catch (Exception innerException) {
                    logger.error("Failed to update user '{}' in realm '{}' even without password change.",
                            userToImport.getUsername(), realmName, innerException);
                    throw innerException;
                }
            } else {
                logger.warn("Failed to update user '{}' in realm '{}': {}", userToImport.getUsername(), realmName, errorMessage);
                throw e;
            }
        }

        private void removePasswordFromCredentials(UserRepresentation user) {
            if (user.getCredentials() != null) {
                List<CredentialRepresentation> credentialsWithoutPassword = user.getCredentials().stream()
                        .filter(cred -> !CredentialRepresentation.PASSWORD.equals(cred.getType()))
                        .collect(Collectors.toList());
                user.setCredentials(credentialsWithoutPassword.isEmpty() ? null : credentialsWithoutPassword);
            }
        }

        private boolean isPasswordHistoryViolation(String errorMessage) {
            if (errorMessage == null) return false;
            String lowerCaseError = errorMessage.toLowerCase();
            return lowerCaseError.contains("invalidpasswordhistorymessage")
                    || lowerCaseError.contains("password history")
                    || lowerCaseError.contains("passwordpolicynotmetexception");
        }

        private String[] getIgnoredPropertiesForUpdate() {
            Set<String> ignored = new LinkedHashSet<>();
            ignored.addAll(Arrays.asList(ALWAYS_IGNORED_PROPERTIES_FOR_UPDATE));

            Collection<String> configuredIgnored = null;
            if (importConfigProperties != null && importConfigProperties.getBehaviors() != null) {
                configuredIgnored = importConfigProperties.getBehaviors().getUserUpdateIgnoredProperties();
            }

            if (configuredIgnored != null) {
                for (String prop : configuredIgnored) {
                    if (prop == null) continue;
                    String trimmed = prop.trim();
                    if (trimmed.isEmpty()) continue;
                    ignored.add(trimmed);
                }
            }

            return ignored.toArray(new String[0]);
        }

        private void handleGroups() {
            List<String> userGroupsToUpdate = userToImport.getGroups();
            if (userGroupsToUpdate == null) {
                userGroupsToUpdate = Collections.emptyList();
            }

            // Unify group name & group path
            userGroupsToUpdate = userGroupsToUpdate
                    .stream().map(groupName -> groupName.startsWith("/") ? groupName : "/" + groupName)
                    .toList();

            List<String> existingUserGroups = userRepository.getGroups(realmName, userToImport)
                    .stream().map(GroupRepresentation::getPath)
                    .toList();

            handleGroupsToBeAdded(userGroupsToUpdate, existingUserGroups);
            if (!isMergeGroupsEnabled()) {
                handleGroupsToBeRemoved(userGroupsToUpdate, existingUserGroups);
            }
        }

        private void handleGroupsToBeAdded(
                List<String> userGroupsToUpdate,
                List<String> existingUserGroupsToUpdate
        ) {
            List<String> groupsToAdd = searchForMissing(userGroupsToUpdate, existingUserGroupsToUpdate);
            if (groupsToAdd.isEmpty()) return;

            List<GroupRepresentation> groups = groupRepository.findGroupsByGroupPath(realmName, groupsToAdd);

            logger.debug("Add groups {} to user '{}' in realm '{}'",
                    groupsToAdd, userToImport.getUsername(), realmName);

            groupRepository.addGroupsToUser(realmName, userToImport.getUsername(), groups);
        }

        private void handleGroupsToBeRemoved(
                List<String> userGroupsToUpdate,
                List<String> existingUserGroupsToUpdate
        ) {
            List<String> groupsToDelete = searchForMissing(existingUserGroupsToUpdate, userGroupsToUpdate);
            if (groupsToDelete.isEmpty()) return;

            List<GroupRepresentation> groups = groupRepository.findGroupsByGroupPath(realmName, groupsToDelete);

            logger.debug("Remove groups {} from user '{}' in realm '{}'",
                    groupsToDelete, userToImport.getUsername(), realmName);

            groupRepository.removeGroupsFromUser(realmName, userToImport.getUsername(), groups);
        }

        private void handleRealmRoles() {
            List<String> usersRealmLevelRolesToUpdate = userToImport.getRealmRoles();
            if (usersRealmLevelRolesToUpdate == null) {
                usersRealmLevelRolesToUpdate = Collections.emptyList();
            }

            List<String> existingUsersRealmLevelRoles = roleRepository
                    .getUserRealmLevelRoles(realmName, userToImport.getUsername());

            handleRolesToBeAdded(usersRealmLevelRolesToUpdate, existingUsersRealmLevelRoles);
            if (!isMergeRolesEnabled()) {
                handleRolesToBeRemoved(usersRealmLevelRolesToUpdate, existingUsersRealmLevelRoles);
            }
        }

        private void handleRolesToBeAdded(List<String> usersRealmLevelRolesToUpdate, List<String> existingUsersRealmLevelRoles) {
            List<String> rolesToAdd = searchForMissing(usersRealmLevelRolesToUpdate, existingUsersRealmLevelRoles);
            if (rolesToAdd.isEmpty()) return;

            List<RoleRepresentation> realmRoles = roleRepository.searchRealmRoles(realmName, rolesToAdd);

            logger.debug("Add realm-level roles {} to user '{}' in realm '{}'",
                    rolesToAdd, userToImport.getUsername(), realmName);

            roleRepository.addRealmRolesToUser(realmName, userToImport.getUsername(), realmRoles);
        }

        private void handleRolesToBeRemoved(List<String> usersRealmLevelRolesToUpdate, List<String> existingUsersRealmLevelRoles) {
            List<String> rolesToDelete = searchForMissing(existingUsersRealmLevelRoles, usersRealmLevelRolesToUpdate);
            if (!importConfigProperties.getBehaviors().isRemoveDefaultRoleFromUser()) {
                rolesToDelete.remove("default-roles-" + realmName.toLowerCase());
            }

            if (rolesToDelete.isEmpty()) return;

            List<RoleRepresentation> realmRoles = roleRepository.searchRealmRoles(realmName, rolesToDelete);

            logger.debug("Remove realm-level roles {} from user '{}' in realm '{}'",
                    rolesToDelete, userToImport.getUsername(), realmName);

            roleRepository.removeRealmRolesForUser(realmName, userToImport.getUsername(), realmRoles);
        }

        private void handleClientRoles() {
            Map<String, List<String>> clientRolesToImport = Optional.ofNullable(userToImport.getClientRoles())
                    .orElseGet(Collections::emptyMap);
            Map<String, List<String>> existingClientsRoles = roleRepository
                    .getUserClientLevelRoles(realmName, userToImport.getUsername());

            for (Map.Entry<String, List<String>> existing : existingClientsRoles.entrySet()) {
                List<String> rolesToImport = clientRolesToImport.get(existing.getKey());

                if (rolesToImport == null) {
                    ClientRepresentation client = clientRepository.getByClientId(realmName, existing.getKey());
                    if (KeycloakUtil.isDefaultClient(client)) {
                        // Do not remove keycloak default client's roles when they are not in the configuration
                        continue;
                    }
                    rolesToImport = Collections.emptyList();
                }
                setupClientRoles(
                        existing.getKey(),
                        existing.getValue(),
                        rolesToImport);
            }
            for (Map.Entry<String, List<String>> toImport : clientRolesToImport.entrySet()) {
                if (!existingClientsRoles.containsKey(toImport.getKey())) {
                    setupClientRoles(
                            toImport.getKey(),
                            Collections.emptyList(),
                            toImport.getValue());
                }
            }
        }

        private void setupClientRoles(String clientId, List<String> existing, List<String> toImport) {
            ClientRoleImport clientRoleImport = new ClientRoleImport(clientId, existing, toImport);
            clientRoleImport.importClientRoles();
        }

        @SuppressWarnings("java:S6204")
        private List<String> searchForMissing(List<String> searchedFor, List<String> trawled) {
            return searchedFor.stream().filter(role -> !trawled.contains(role)).collect(Collectors.toList());
        }

        private class ClientRoleImport {
            private final String clientId;
            private final List<String> existingClientLevelRoles;
            private final List<String> clientRolesToImport;

            private ClientRoleImport(String clientId,
                                     List<String> existingClientLevelRoles,
                                     List<String> clientRolesToImport) {

                this.clientId = clientId;
                this.existingClientLevelRoles = existingClientLevelRoles;
                this.clientRolesToImport = clientRolesToImport;
            }

            public void importClientRoles() {
                handleClientRolesToBeAdded();
                handleClientRolesToBeRemoved();
            }

            private void handleClientRolesToBeAdded() {
                List<String> clientRolesToAdd = searchForMissing(clientRolesToImport, existingClientLevelRoles);
                if (clientRolesToAdd.isEmpty()) return;

                List<RoleRepresentation> clientRoles = roleRepository
                        .getClientRolesByName(realmName, clientId, clientRolesToAdd);

                logger.debug("Add client-level roles {} for client '{}' to user '{}' in realm '{}'",
                        clientRolesToAdd, clientId, userToImport.getUsername(), realmName);

                try {
                    roleRepository.addClientRolesToUser(realmName, userToImport.getUsername(), clientId, clientRoles);
                } catch (ForbiddenException error) {
                    throw explainForbiddenRoleMapping(error, "assign", clientRolesToAdd);
                }
            }

            private void handleClientRolesToBeRemoved() {
                List<String> clientRolesToRemove = searchForMissing(existingClientLevelRoles, clientRolesToImport);
                if (clientRolesToRemove.isEmpty()) return;

                List<RoleRepresentation> clientRoles = roleRepository
                        .getClientRolesByName(realmName, clientId, clientRolesToRemove);

                logger.debug("Remove client-level roles {} for client '{}' from user '{}' in realm '{}'",
                        clientRolesToRemove, clientId, userToImport.getUsername(), realmName);

                try {
                    roleRepository.removeClientRolesForUser(realmName, userToImport.getUsername(), clientId, clientRoles);
                } catch (ForbiddenException error) {
                    throw explainForbiddenRoleMapping(error, "remove", clientRolesToRemove);
                }
            }

            /**
             * Keycloak only lets some admins assign or remove the admin roles of {@code realm-management}
             * ({@code RolePermissions#canMapRole} and {@code RolePermissionsV2#canMapRealmAdminRole}). A 403 for these
             * roles says which account is missing what, other 403s are passed on unchanged.
             */
            private RuntimeException explainForbiddenRoleMapping(ForbiddenException error, String action, List<String> roleNames) {
                if (!ClientImportService.REALM_MANAGEMENT_CLIENT_ID.equals(clientId)) {
                    return error;
                }

                return new ImportProcessingException(String.format(
                        "Cannot %s the roles %s of client '%s' for user '%s' in realm '%s': Keycloak refused it with 403 Forbidden."
                                + " With fine-grained admin permissions v2 ('adminPermissionsEnabled: true'), only a server admin"
                                + " (role 'admin' in the admin realm) or a realm admin (role 'realm-admin' of client 'realm-management')"
                                + " can assign or remove these roles. Without adminPermissionsEnabled, the account keycloak-config-cli"
                                + " logs in with needs 'manage-users' and must hold these roles itself.",
                        action, roleNames, clientId, userToImport.getUsername(), realmName
                ), error);
            }
        }
    }
}
