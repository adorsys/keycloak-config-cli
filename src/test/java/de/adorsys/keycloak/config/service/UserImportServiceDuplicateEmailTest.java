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

import de.adorsys.keycloak.config.model.RealmImport;
import de.adorsys.keycloak.config.properties.ImportConfigProperties;
import de.adorsys.keycloak.config.properties.ImportConfigProperties.ImportBehaviorsProperties;
import de.adorsys.keycloak.config.repository.ClientRepository;
import de.adorsys.keycloak.config.repository.GroupRepository;
import de.adorsys.keycloak.config.repository.RealmRepository;
import de.adorsys.keycloak.config.repository.RoleRepository;
import de.adorsys.keycloak.config.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.UserRepresentation;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Issue #1858: users sharing an email address must be created as separate users instead of the
 * email/name fallback lookup renaming an already imported user.
 */
class UserImportServiceDuplicateEmailTest {

    private static final String REALM = "test";
    private static final String EMAIL = "bob.ross@example.org";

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
        when(userRepository.search(eq(REALM), anyString())).thenReturn(Optional.empty());
    }

    private void givenRealm(Boolean duplicateEmailsAllowed) {
        RealmRepresentation realm = new RealmRepresentation();
        realm.setRealm(REALM);
        realm.setRegistrationEmailAsUsername(false);
        realm.setDuplicateEmailsAllowed(duplicateEmailsAllowed);
        when(realmRepository.get(REALM)).thenReturn(realm);
    }

    private static UserRepresentation user(String username) {
        UserRepresentation user = new UserRepresentation();
        user.setUsername(username);
        user.setFirstName("Bob");
        user.setLastName("Ross");
        user.setEmail(EMAIL);
        user.setEnabled(true);
        return user;
    }

    private static UserRepresentation existing(String id, String username) {
        UserRepresentation user = user(username);
        user.setId(id);
        return user;
    }

    private static RealmImport realmImport(UserRepresentation... users) {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm(REALM);
        realmImport.setUsers(List.of(users));
        return realmImport;
    }

    @Test
    void shouldCreateSecondUserWithSameEmailWhenDuplicateEmailsAllowed() {
        givenRealm(true);
        // "adm-bob" was created first and would match "bob" by email/first/last name
        when(userRepository.searchByAttributes(REALM, EMAIL, "Bob", "Ross"))
                .thenReturn(Optional.of(existing("id-adm-bob", "adm-bob")));

        userImportService.doImport(realmImport(user("adm-bob"), user("bob")));

        verify(userRepository).create(eq(REALM), argThat(u -> "adm-bob".equals(u.getUsername())));
        verify(userRepository).create(eq(REALM), argThat(u -> "bob".equals(u.getUsername())));
        verify(userRepository, never()).searchByAttributes(anyString(), anyString(), any(), any());
        verify(userRepository, never()).updateUser(anyString(), any(UserRepresentation.class));
    }

    @Test
    void shouldNotRenameAnotherUserDeclaredInTheSameImport() {
        // even without duplicateEmailsAllowed, a user declared in the import is never treated as
        // the previous identity of another imported user
        givenRealm(false);
        when(userRepository.searchByAttributes(REALM, EMAIL, "Bob", "Ross"))
                .thenReturn(Optional.of(existing("id-adm-bob", "adm-bob")));

        userImportService.doImport(realmImport(user("adm-bob"), user("bob")));

        verify(userRepository).create(eq(REALM), argThat(u -> "bob".equals(u.getUsername())));
        verify(userRepository, never()).updateUser(anyString(), any(UserRepresentation.class));
    }

    @Test
    void shouldStillRenameUserNoLongerDeclaredInImport() {
        // #1204: username changed in configuration, old user found by email/first/last name
        givenRealm(false);
        when(userRepository.searchByAttributes(REALM, EMAIL, "Bob", "Ross"))
                .thenReturn(Optional.of(existing("id-old-bob", "old-bob")));

        userImportService.doImport(realmImport(user("bob")));

        verify(userRepository).updateUser(eq(REALM),
                argThat(u -> "id-old-bob".equals(u.getId()) && "bob".equals(u.getUsername())));
        verify(userRepository, never()).create(anyString(), any(UserRepresentation.class));
    }

    @Test
    void shouldUpdateMatchedUserWhenImportCarriesIdOfAnotherInstance() {
        givenRealm(false);
        when(userRepository.search(REALM, "bob")).thenReturn(Optional.of(existing("id-on-this-server", "bob")));

        UserRepresentation exported = user("bob");
        exported.setId("id-from-another-instance");
        exported.setFirstName("Robert");

        userImportService.doImport(realmImport(exported));

        verify(userRepository).updateUser(eq(REALM),
                argThat(u -> "id-on-this-server".equals(u.getId()) && "Robert".equals(u.getFirstName())));
    }

    @Test
    void shouldMatchImportedUsernamesCaseInsensitively() {
        givenRealm(false);
        when(userRepository.searchByAttributes(REALM, EMAIL, "Bob", "Ross"))
                .thenReturn(Optional.of(existing("id-adm-bob", "adm-bob")));

        userImportService.doImport(realmImport(user("ADM-Bob"), user("bob")));

        verify(userRepository).create(eq(REALM), argThat(u -> "bob".equals(u.getUsername())));
        verify(userRepository, never()).updateUser(anyString(), any(UserRepresentation.class));
    }
}
