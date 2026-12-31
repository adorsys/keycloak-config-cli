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
import de.adorsys.keycloak.config.model.OrganizationIdentityProviderLinkRepresentation;
import de.adorsys.keycloak.config.model.RoutedOrganizationDomainRepresentation;
import de.adorsys.keycloak.config.properties.ImportConfigProperties;
import de.adorsys.keycloak.config.provider.KeycloakProvider;
import de.adorsys.keycloak.config.repository.OrganizationInvitationRepository;
import de.adorsys.keycloak.config.repository.OrganizationRepository;
import de.adorsys.keycloak.config.repository.UserRepository;
import de.adorsys.keycloak.config.util.JsonUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.keycloak.representations.idm.IdentityProviderRepresentation;
import org.keycloak.representations.idm.MemberRepresentation;
import org.keycloak.representations.idm.OrganizationDomainRepresentation;
import org.keycloak.representations.idm.OrganizationRepresentation;
import org.keycloak.representations.idm.UserRepresentation;

import jakarta.ws.rs.NotFoundException;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static de.adorsys.keycloak.config.properties.ImportConfigProperties.ImportManagedProperties.ImportManagedPropertiesValues;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrganizationImportServiceTest {

    @TempDir
    private Path lockDirectory;

    private OrganizationRepository organizationRepository;
    private OrganizationInvitationRepository invitationRepository;
    private UserRepository userRepository;
    private ImportConfigProperties importConfigProperties;
    private ImportConfigProperties.ImportManagedProperties managedProperties;
    private KeycloakProvider keycloakProvider;

    private OrganizationImportService service;

    @BeforeEach
    void setUp() {
        organizationRepository = mock(OrganizationRepository.class);
        invitationRepository = mock(OrganizationInvitationRepository.class);
        userRepository = mock(UserRepository.class);
        importConfigProperties = mock(ImportConfigProperties.class);
        managedProperties = mock(ImportConfigProperties.ImportManagedProperties.class);
        keycloakProvider = mock(KeycloakProvider.class);

        when(importConfigProperties.getManaged()).thenReturn(managedProperties);
        when(managedProperties.getOrganization()).thenReturn(ImportManagedPropertiesValues.NO_DELETE);
        when(keycloakProvider.getKeycloakVersion()).thenReturn("26.8.2");

        service = new OrganizationImportService(
                organizationRepository, invitationRepository, userRepository, importConfigProperties, keycloakProvider,
                mock(OrganizationGroupImportService.class), new OrganizationInvitationLock(lockDirectory.toString()));
    }

    @Test
    void doImport_shouldReturnWhenOrganizationsRawIsNull() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");

        service.doImport(realmImport);

        verify(organizationRepository, never()).getAll(anyString());
        verify(organizationRepository, never()).create(anyString(), any());
    }

    @Test
    void doImport_shouldReturnWhenOrganizationsIsEmpty() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(Collections.emptyList());

        service.doImport(realmImport);

        verify(organizationRepository, never()).getAll(anyString());
        verify(organizationRepository, never()).create(anyString(), any());
    }

    @Test
    void doImport_shouldNotSendGroupsWithTheOrganization() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");

        Map<String, Object> imported = new HashMap<>();
        imported.put("alias", "org-a");
        imported.put("groups", List.of(Map.of("name", "engineering")));
        realmImport.setOrganizationsRaw(List.of(imported));

        when(organizationRepository.create(eq("test"), any())).thenReturn("org-a-id");
        OrganizationRepresentation created = new OrganizationRepresentation();
        created.setAlias("org-a");
        created.setId("org-a-id");
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(created);

        service.doImport(realmImport);

        // Keycloak before 26.6 rejects the property; groups go through the organization groups API
        verify(organizationRepository).create(eq("test"), argThat(organization -> !JsonUtil.toJson(organization).contains("\"groups\":[")));
    }

    @Test
    void doImport_fullManaged_shouldDeleteOrganizationsMissingInImport() {
        when(managedProperties.getOrganization()).thenReturn(ImportManagedPropertiesValues.FULL);

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");

        Map<String, Object> imported = new HashMap<>();
        imported.put("alias", "org-a");
        realmImport.setOrganizationsRaw(List.of(imported));

        OrganizationRepresentation existing = new OrganizationRepresentation();
        existing.setAlias("org-to-delete");
        existing.setId("org-to-delete-id");


        when(organizationRepository.getAll("test")).thenReturn(List.of(existing));
        when(organizationRepository.create(eq("test"), any())).thenReturn("org-a-id");

        OrganizationRepresentation created = new OrganizationRepresentation();
        created.setAlias("org-a");
        created.setId("org-a-id");
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(created);

        when(organizationRepository.getIdentityProviders(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());
        when(organizationRepository.getMembers(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());

        service.doImport(realmImport);

        verify(organizationRepository, times(1)).delete(eq("test"), eq(existing));
        verify(organizationRepository, times(1)).create(eq("test"), any(OrganizationRepresentation.class));
    }

    @Test
    void doImport_fullManaged_shouldFailWithoutDeletingWhenOmittedOrganizationHasInvitations() {
        when(managedProperties.getOrganization()).thenReturn(ImportManagedPropertiesValues.FULL);

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");

        Map<String, Object> imported = new HashMap<>();
        imported.put("alias", "org-a");
        realmImport.setOrganizationsRaw(List.of(imported));

        OrganizationRepresentation existing = new OrganizationRepresentation();
        existing.setAlias("org-to-delete");
        existing.setId("org-to-delete-id");

        OrganizationRepresentation withInvitations = new OrganizationRepresentation();
        withInvitations.setAlias("org-with-invitations");
        withInvitations.setId("org-with-invitations-id");

        when(organizationRepository.getAll("test")).thenReturn(List.of(existing, withInvitations));
        when(invitationRepository.hasInvitations("test", withInvitations.getId())).thenReturn(true);
        when(organizationRepository.create(eq("test"), any())).thenReturn("org-a-id");

        OrganizationRepresentation created = new OrganizationRepresentation();
        created.setAlias("org-a");
        created.setId("org-a-id");
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(created);

        when(organizationRepository.getIdentityProviders(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());
        when(organizationRepository.getMembers(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());

        ImportProcessingException error = assertThrows(ImportProcessingException.class, () -> service.doImport(realmImport));

        assertTrue(error.getMessage().contains("[org-with-invitations]"), error.getMessage());
        verify(organizationRepository, never()).delete(eq("test"), any(OrganizationRepresentation.class));
        verify(organizationRepository, never()).create(eq("test"), any(OrganizationRepresentation.class));
    }

    @Test
    void doImport_fullManaged_shouldRemoveMembersMissingFromImport() {
        when(managedProperties.getOrganization()).thenReturn(ImportManagedPropertiesValues.FULL);

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");

        Map<String, Object> imported = new HashMap<>();
        imported.put("alias", "org-a");
        // members intentionally omitted => empty/null => triggers removal of existing members when FULL
        realmImport.setOrganizationsRaw(List.of(imported));

        when(organizationRepository.getAll("test")).thenReturn(Collections.emptyList());
        when(organizationRepository.create(eq("test"), any())).thenReturn("org-a-id");

        OrganizationRepresentation created = new OrganizationRepresentation();
        created.setAlias("org-a");
        created.setId("org-a-id");
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(created);

        when(organizationRepository.getIdentityProviders(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());

        MemberRepresentation existingMember = new MemberRepresentation();
        existingMember.setUsername("bob");
        when(organizationRepository.getMembers(eq("test"), eq("org-a-id"))).thenReturn(List.of(existingMember));

        UserRepresentation user = new UserRepresentation();
        user.setId("bob-id");
        when(userRepository.search(eq("test"), eq("bob"))).thenReturn(Optional.of(user));

        service.doImport(realmImport);

        verify(organizationRepository, times(1)).removeMember(eq("test"), eq("org-a-id"), eq("bob-id"));
    }

    @Test
    void doImport_shouldUpdateExistingOrganizationAndManageIdpsAndMembers() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");

        Map<String, Object> imported = new HashMap<>();
        imported.put("alias", "org-a");
        imported.put("description", "new-desc");
        imported.put("identityProviders", List.of(Map.of("alias", "idp-a")));
        imported.put("members", List.of(Map.of("username", "alice")));
        realmImport.setOrganizationsRaw(List.of(imported));

        OrganizationRepresentation existing = new OrganizationRepresentation();
        existing.setId("org-a-id");
        existing.setAlias("org-a");
        existing.setDescription("old-desc");
        when(organizationRepository.getAll("test")).thenReturn(List.of(existing));

        OrganizationRepresentation resolved = new OrganizationRepresentation();
        resolved.setId("org-a-id");
        resolved.setAlias("org-a");
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(resolved);

        IdentityProviderRepresentation idpToAdd = new IdentityProviderRepresentation();
        idpToAdd.setAlias("idp-a");
        when(organizationRepository.getIdentityProviders(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());

        MemberRepresentation member = new MemberRepresentation();
        member.setUsername("alice");
        when(organizationRepository.getMembers(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());

        UserRepresentation alice = new UserRepresentation();
        alice.setId("alice-id");
        when(userRepository.search(eq("test"), eq("alice"))).thenReturn(Optional.of(alice));

        service.doImport(realmImport);

        verify(organizationRepository, times(1)).update(eq("test"), any(OrganizationRepresentation.class));
        verify(organizationRepository, times(1)).addIdentityProvider(eq("test"), eq("org-a-id"), eq("idp-a"));
        verify(organizationRepository, times(1)).addMember(eq("test"), eq("org-a-id"), eq("alice-id"));
    }

    @Test
    void doImport_fullManaged_shouldRemoveIdpsWhenImportHasNone() {
        when(managedProperties.getOrganization()).thenReturn(ImportManagedPropertiesValues.FULL);

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");

        Map<String, Object> imported = new HashMap<>();
        imported.put("alias", "org-a");
        realmImport.setOrganizationsRaw(List.of(imported));

        when(organizationRepository.getAll("test")).thenReturn(Collections.emptyList());
        when(organizationRepository.create(eq("test"), any())).thenReturn("org-a-id");

        OrganizationRepresentation created = new OrganizationRepresentation();
        created.setAlias("org-a");
        created.setId("org-a-id");
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(created);

        IdentityProviderRepresentation existingIdp = new IdentityProviderRepresentation();
        existingIdp.setAlias("idp-old");
        when(organizationRepository.getIdentityProviders(eq("test"), eq("org-a-id"))).thenReturn(List.of(existingIdp));
        when(organizationRepository.getMembers(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());

        service.doImport(realmImport);

        verify(organizationRepository, times(1)).removeIdentityProvider(eq("test"), eq("org-a-id"), eq("idp-old"));
    }

    @Test
    void doImport_fullManaged_shouldRemoveIdentityProvidersMissingFromImport() {
        when(managedProperties.getOrganization()).thenReturn(ImportManagedPropertiesValues.FULL);

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");

        realmImport.setOrganizationsRaw(List.of(
                Map.of(
                        "alias", "org-a",
                        "identityProviders", List.of(Map.of("alias", "idp-keep"))
                )
        ));

        OrganizationRepresentation existing = new OrganizationRepresentation();
        existing.setId("org-a-id");
        existing.setAlias("org-a");
        when(organizationRepository.getAll("test")).thenReturn(List.of(existing));

        OrganizationRepresentation resolved = new OrganizationRepresentation();
        resolved.setId("org-a-id");
        resolved.setAlias("org-a");
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(resolved);

        IdentityProviderRepresentation idpKeep = new IdentityProviderRepresentation();
        idpKeep.setAlias("idp-keep");
        IdentityProviderRepresentation idpRemove = new IdentityProviderRepresentation();
        idpRemove.setAlias("idp-remove");
        when(organizationRepository.getIdentityProviders(eq("test"), eq("org-a-id"))).thenReturn(List.of(idpKeep, idpRemove));

        when(organizationRepository.getMembers(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());

        service.doImport(realmImport);

        verify(organizationRepository, times(1)).removeIdentityProvider(eq("test"), eq("org-a-id"), eq("idp-remove"));
        verify(organizationRepository, never()).removeIdentityProvider(eq("test"), eq("org-a-id"), eq("idp-keep"));
    }

    @Test
    void doImport_shouldUpdateDeclaredIdentityProviderLinkSettings() {
        RealmImport realmImport = realmWithIdentityProviderLink("org-a", "corp", false, "MANAGED");
        mockExistingOrganization(organization("org-a-id", "org-a"));
        when(organizationRepository.getIdentityProviders("test", "org-a-id"))
                .thenReturn(List.of(identityProvider("corp")));
        when(organizationRepository.getIdentityProviderLink("test", "org-a-id", "corp"))
                .thenReturn(identityProviderLink("org-a-id", true, "UNMANAGED"));

        service.doImport(realmImport);

        ArgumentCaptor<OrganizationIdentityProviderLinkRepresentation> updated =
                ArgumentCaptor.forClass(OrganizationIdentityProviderLinkRepresentation.class);
        verify(organizationRepository).updateIdentityProviderLink(
                eq("test"), eq("org-a-id"), eq("corp"), updated.capture());
        assertEquals("org-a-id", updated.getValue().getOrganizationId());
        assertEquals(Boolean.FALSE, updated.getValue().getAutoMembership());
        assertEquals("MANAGED", updated.getValue().getMembershipType());
    }

    @Test
    void doImport_shouldNotUpdateIdentityProviderLinkWhenSettingsAreUnchanged() {
        RealmImport realmImport = realmWithIdentityProviderLink("org-a", "corp", false, "MANAGED");
        mockExistingOrganization(organization("org-a-id", "org-a"));
        when(organizationRepository.getIdentityProviders("test", "org-a-id"))
                .thenReturn(List.of(identityProvider("corp")));
        when(organizationRepository.getIdentityProviderLink("test", "org-a-id", "corp"))
                .thenReturn(identityProviderLink("org-a-id", false, "MANAGED"));

        service.doImport(realmImport);

        verify(organizationRepository, never()).updateIdentityProviderLink(anyString(), anyString(), anyString(), any());
    }

    @Test
    void doImport_shouldKeepAliasOnlyIdentityProviderImportsBackwardCompatible() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(Map.of(
                "alias", "org-a",
                "identityProviders", List.of(Map.of("alias", "corp"))
        )));
        mockExistingOrganization(organization("org-a-id", "org-a"));
        when(organizationRepository.getIdentityProviders("test", "org-a-id"))
                .thenReturn(List.of(identityProvider("corp")));

        service.doImport(realmImport);

        verify(organizationRepository, never()).getIdentityProviderLink(anyString(), anyString(), anyString());
        verify(organizationRepository, never()).updateIdentityProviderLink(anyString(), anyString(), anyString(), any());
    }

    @Test
    void doImport_shouldLinkNewIdentityProviderBeforeUpdatingItsSettings() {
        RealmImport realmImport = realmWithIdentityProviderLink("org-a", "corp", false, "MANAGED");
        mockExistingOrganization(organization("org-a-id", "org-a"));
        when(organizationRepository.getIdentityProviders("test", "org-a-id")).thenReturn(Collections.emptyList());
        when(organizationRepository.getIdentityProviderLink("test", "org-a-id", "corp"))
                .thenReturn(identityProviderLink("org-a-id", true, "UNMANAGED"));

        service.doImport(realmImport);

        InOrder order = inOrder(organizationRepository);
        order.verify(organizationRepository).addIdentityProvider("test", "org-a-id", "corp");
        order.verify(organizationRepository).getIdentityProviderLink("test", "org-a-id", "corp");
        order.verify(organizationRepository)
                .updateIdentityProviderLink(eq("test"), eq("org-a-id"), eq("corp"), any());
    }

    @Test
    void doImport_shouldPreserveIdentityProviderLinkSettingsThatAreNotDeclared() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(Map.of(
                "alias", "org-a",
                "identityProviders", List.of(Map.of("alias", "corp", "autoMembership", false))
        )));
        mockExistingOrganization(organization("org-a-id", "org-a"));
        when(organizationRepository.getIdentityProviders("test", "org-a-id"))
                .thenReturn(List.of(identityProvider("corp")));
        when(organizationRepository.getIdentityProviderLink("test", "org-a-id", "corp"))
                .thenReturn(identityProviderLink("org-a-id", true, "MANAGED"));

        service.doImport(realmImport);

        ArgumentCaptor<OrganizationIdentityProviderLinkRepresentation> updated =
                ArgumentCaptor.forClass(OrganizationIdentityProviderLinkRepresentation.class);
        verify(organizationRepository).updateIdentityProviderLink(
                eq("test"), eq("org-a-id"), eq("corp"), updated.capture());
        assertEquals(Boolean.FALSE, updated.getValue().getAutoMembership());
        assertEquals("MANAGED", updated.getValue().getMembershipType());
    }

    @Test
    void doImport_shouldApplyIndependentSettingsForSharedIdentityProvider() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(
                organizationWithIdentityProviderLink("org-a", "corp", false, "UNMANAGED"),
                organizationWithIdentityProviderLink("org-b", "corp", true, "MANAGED")));

        OrganizationRepresentation orgA = organization("org-a-id", "org-a");
        OrganizationRepresentation orgB = organization("org-b-id", "org-b");
        when(organizationRepository.getAll("test")).thenReturn(List.of(orgA, orgB));
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(orgA);
        when(organizationRepository.getById("test", "org-b-id")).thenReturn(orgB);
        when(organizationRepository.getIdentityProviders(eq("test"), anyString()))
                .thenReturn(List.of(identityProvider("corp")));
        when(organizationRepository.getMembers(eq("test"), anyString())).thenReturn(Collections.emptyList());
        when(organizationRepository.getIdentityProviderLink("test", "org-a-id", "corp"))
                .thenReturn(identityProviderLink("org-a-id", true, "UNMANAGED"));
        when(organizationRepository.getIdentityProviderLink("test", "org-b-id", "corp"))
                .thenReturn(identityProviderLink("org-b-id", true, "UNMANAGED"));

        service.doImport(realmImport);

        verify(organizationRepository).updateIdentityProviderLink(
                eq("test"), eq("org-a-id"), eq("corp"), any());
        verify(organizationRepository).updateIdentityProviderLink(
                eq("test"), eq("org-b-id"), eq("corp"), any());
    }

    @Test
    void doImport_shouldSkipUnsupportedIdentityProviderLinkSettingsBeforeKeycloak268() {
        when(keycloakProvider.getKeycloakVersion()).thenReturn("26.7.4");
        RealmImport realmImport = realmWithIdentityProviderLink("org-a", "corp", false, "MANAGED");
        mockExistingOrganization(organization("org-a-id", "org-a"));
        when(organizationRepository.getIdentityProviders("test", "org-a-id"))
                .thenReturn(List.of(identityProvider("corp")));

        service.doImport(realmImport);

        verify(organizationRepository, never()).getIdentityProviderLink(anyString(), anyString(), anyString());
        verify(organizationRepository, never()).updateIdentityProviderLink(anyString(), anyString(), anyString(), any());
    }

    @Test
    void doImport_shouldNotUpdateWhenNoChangesDetected() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(Map.of("alias", "org-a")));

        OrganizationRepresentation existing = new OrganizationRepresentation();
        existing.setId("org-a-id");
        existing.setAlias("org-a");
        when(organizationRepository.getAll("test")).thenReturn(List.of(existing));

        OrganizationRepresentation resolved = new OrganizationRepresentation();
        resolved.setId("org-a-id");
        resolved.setAlias("org-a");
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(resolved);

        when(organizationRepository.getIdentityProviders(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());
        when(organizationRepository.getMembers(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());

        service.doImport(realmImport);

        verify(organizationRepository, never()).update(eq("test"), any(OrganizationRepresentation.class));
    }

    @Test
    void doImport_shouldNotAddMemberWhenAlreadyPresent() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(
                Map.of(
                        "alias", "org-a",
                        "members", List.of(Map.of("username", "alice"))
                )
        ));

        when(organizationRepository.getAll("test")).thenReturn(Collections.emptyList());
        when(organizationRepository.create(eq("test"), any())).thenReturn("org-a-id");

        OrganizationRepresentation created = new OrganizationRepresentation();
        created.setAlias("org-a");
        created.setId("org-a-id");
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(created);

        when(organizationRepository.getIdentityProviders(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());

        MemberRepresentation existingMember = new MemberRepresentation();
        existingMember.setUsername("alice");
        when(organizationRepository.getMembers(eq("test"), eq("org-a-id"))).thenReturn(List.of(existingMember));

        UserRepresentation alice = new UserRepresentation();
        alice.setId("alice-id");
        when(userRepository.search(eq("test"), eq("alice"))).thenReturn(Optional.of(alice));

        service.doImport(realmImport);

        verify(organizationRepository, never()).addMember(eq("test"), eq("org-a-id"), anyString());
    }

    @Test
    void doImport_fullManaged_shouldRemoveMembersMissingFromConfiguredList() {
        when(managedProperties.getOrganization()).thenReturn(ImportManagedPropertiesValues.FULL);

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(
                Map.of(
                        "alias", "org-a",
                        "members", List.of(Map.of("username", "alice"))
                )
        ));

        when(organizationRepository.getAll("test")).thenReturn(Collections.emptyList());
        when(organizationRepository.create(eq("test"), any())).thenReturn("org-a-id");

        OrganizationRepresentation created = new OrganizationRepresentation();
        created.setAlias("org-a");
        created.setId("org-a-id");
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(created);

        when(organizationRepository.getIdentityProviders(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());

        MemberRepresentation existingMember = new MemberRepresentation();
        existingMember.setUsername("bob");
        when(organizationRepository.getMembers(eq("test"), eq("org-a-id"))).thenReturn(List.of(existingMember));

        UserRepresentation bob = new UserRepresentation();
        bob.setId("bob-id");
        when(userRepository.search(eq("test"), eq("bob"))).thenReturn(Optional.of(bob));

        UserRepresentation alice = new UserRepresentation();
        alice.setId("alice-id");
        when(userRepository.search(eq("test"), eq("alice"))).thenReturn(Optional.of(alice));

        service.doImport(realmImport);

        verify(organizationRepository, times(1)).removeMember(eq("test"), eq("org-a-id"), eq("bob-id"));
    }

    @Test
    void doImport_shouldFailWhenMemberUserNotFound() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");

        Map<String, Object> imported = new HashMap<>();
        imported.put("alias", "org-a");
        realmImport.setOrganizationsRaw(List.of(imported));

        when(organizationRepository.getAll("test")).thenReturn(Collections.emptyList());
        when(organizationRepository.create(eq("test"), any())).thenReturn("org-a-id");

        OrganizationRepresentation created = new OrganizationRepresentation();
        created.setAlias("org-a");
        created.setId("org-a-id");
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(created);

        when(organizationRepository.getIdentityProviders(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());
        when(organizationRepository.getMembers(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());

        realmImport.setOrganizationsRaw(List.of(
                Map.of("alias", "org-a", "members", List.of(Map.of("username", "missing-user")))
        ));

        when(userRepository.search(eq("test"), eq("missing-user"))).thenReturn(Optional.empty());

        ImportProcessingException error = assertThrows(ImportProcessingException.class, () -> service.doImport(realmImport));

        assertEquals("Cannot add user 'missing-user' to organization 'org-a' in realm 'test': user not found", error.getMessage());
        verify(organizationRepository, never()).addMember(eq("test"), eq("org-a-id"), anyString());
    }

    @Test
    void doImport_shouldFailWithoutChangesWhenAnAliasIsMissing() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(Map.of("alias", "org-a"), Map.of("alias", "", "name", "invalid")));

        ImportProcessingException error = assertThrows(ImportProcessingException.class, () -> service.doImport(realmImport));

        assertEquals("Cannot import organization 'invalid' in realm 'test': alias is missing", error.getMessage());
        verify(organizationRepository, never()).create(anyString(), any());
    }

    @Test
    void doImport_shouldFailWithoutChangesWhenAnAliasIsDeclaredTwice() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(
                Map.of("alias", "created", "name", "Created"),
                Map.of("alias", "created", "name", "Duplicate")));

        ImportProcessingException error = assertThrows(ImportProcessingException.class, () -> service.doImport(realmImport));

        assertEquals("Cannot import organizations in realm 'test': alias 'created' is declared more than once", error.getMessage());
        verify(organizationRepository, never()).create(anyString(), any());
    }

    @Test
    void doImport_shouldFailWhenKeycloakRefusesToLinkAnIdentityProvider() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(
                Map.of("alias", "org-a", "identityProviders", List.of(Map.of("alias", "missing-idp")))));

        OrganizationRepresentation existing = new OrganizationRepresentation();
        existing.setId("org-a-id");
        existing.setAlias("org-a");
        when(organizationRepository.getAll("test")).thenReturn(List.of(existing));
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(existing);
        when(organizationRepository.getIdentityProviders(eq("test"), eq("org-a-id"))).thenReturn(Collections.emptyList());
        ImportProcessingException refused = new ImportProcessingException("Cannot link identity provider: HTTP 400");
        doThrow(refused).when(organizationRepository).addIdentityProvider("test", "org-a-id", "missing-idp");

        ImportProcessingException error = assertThrows(ImportProcessingException.class, () -> service.doImport(realmImport));

        assertSame(refused, error);
    }

    @Test
    void doImport_shouldCreateOrganizationWithoutRoutingThenLinkIdpThenRouteDomain() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(Map.of(
                "alias", "org-a",
                "domains", List.of(Map.of("name", "a.example", "identityProviderAlias", "corp", "autoRedirect", true)),
                "identityProviders", List.of(Map.of("alias", "corp"))
        )));

        when(organizationRepository.getAll("test")).thenReturn(Collections.emptyList());
        when(organizationRepository.create(eq("test"), any())).thenReturn("org-a-id");
        when(organizationRepository.getById("test", "org-a-id"))
                .thenReturn(organization("org-a-id", "org-a", domain("a.example", false, null, false)));
        when(organizationRepository.getIdentityProviders("test", "org-a-id")).thenReturn(Collections.emptyList());
        when(organizationRepository.getMembers("test", "org-a-id")).thenReturn(Collections.emptyList());

        service.doImport(realmImport);

        InOrder order = inOrder(organizationRepository);
        ArgumentCaptor<OrganizationRepresentation> created = ArgumentCaptor.forClass(OrganizationRepresentation.class);
        order.verify(organizationRepository).create(eq("test"), created.capture());
        order.verify(organizationRepository).addIdentityProvider("test", "org-a-id", "corp");
        ArgumentCaptor<OrganizationRepresentation> updated = ArgumentCaptor.forClass(OrganizationRepresentation.class);
        order.verify(organizationRepository).update(eq("test"), updated.capture());

        RoutedOrganizationDomainRepresentation createdDomain = onlyDomain(created.getValue());
        assertEquals("a.example", createdDomain.getName());
        assertNull(createdDomain.getIdentityProviderAlias());
        assertNull(createdDomain.getAutoRedirect());

        RoutedOrganizationDomainRepresentation routedDomain = onlyDomain(updated.getValue());
        assertEquals("corp", routedDomain.getIdentityProviderAlias());
        assertEquals(Boolean.TRUE, routedDomain.getAutoRedirect());
    }

    @Test
    void doImport_shouldKeepDomainRoutingNotDeclaredInImport() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(Map.of(
                "alias", "org-a",
                "description", "new-desc",
                "domains", List.of(Map.of("name", "a.example"))
        )));

        mockExistingOrganization(organization("org-a-id", "org-a", domain("a.example", true, "corp", true)));

        service.doImport(realmImport);

        ArgumentCaptor<OrganizationRepresentation> updated = ArgumentCaptor.forClass(OrganizationRepresentation.class);
        verify(organizationRepository).update(eq("test"), updated.capture());
        assertEquals("new-desc", updated.getValue().getDescription());
        RoutedOrganizationDomainRepresentation domain = onlyDomain(updated.getValue());
        assertEquals("corp", domain.getIdentityProviderAlias());
        assertEquals(Boolean.TRUE, domain.getAutoRedirect());
        assertEquals(true, domain.isVerified());
    }

    @Test
    void doImport_shouldNotUpdateWhenDomainRoutingIsUnchanged() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(Map.of(
                "alias", "org-a",
                "domains", List.of(Map.of("name", "a.example", "identityProviderAlias", "corp", "autoRedirect", true))
        )));

        mockExistingOrganization(organization("org-a-id", "org-a", domain("a.example", false, "corp", true)));

        service.doImport(realmImport);

        verify(organizationRepository, never()).update(eq("test"), any(OrganizationRepresentation.class));
    }

    @Test
    void doImport_shouldLinkNewIdentityProviderBeforeRoutingDomainToIt() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(Map.of(
                "alias", "org-a",
                "domains", List.of(Map.of("name", "a.example", "identityProviderAlias", "corp", "autoRedirect", true)),
                "identityProviders", List.of(Map.of("alias", "corp"))
        )));

        mockExistingOrganization(organization("org-a-id", "org-a", domain("a.example", false, null, false)));

        service.doImport(realmImport);

        InOrder order = inOrder(organizationRepository);
        order.verify(organizationRepository).addIdentityProvider("test", "org-a-id", "corp");
        order.verify(organizationRepository).update(eq("test"), any(OrganizationRepresentation.class));
    }

    @Test
    void doImport_shouldRemoveDomainRoutingWhenAliasIsEmpty() {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(Map.of(
                "alias", "org-a",
                "domains", List.of(Map.of("name", "a.example", "identityProviderAlias", ""))
        )));

        mockExistingOrganization(organization("org-a-id", "org-a", domain("a.example", false, "corp", true)));

        service.doImport(realmImport);

        ArgumentCaptor<OrganizationRepresentation> updated = ArgumentCaptor.forClass(OrganizationRepresentation.class);
        verify(organizationRepository).update(eq("test"), updated.capture());
        RoutedOrganizationDomainRepresentation domain = onlyDomain(updated.getValue());
        assertNull(domain.getIdentityProviderAlias());
        assertEquals(Boolean.FALSE, domain.getAutoRedirect());
    }

    @Test
    void doImport_fullManaged_shouldUnrouteDomainBeforeUnlinkingIdentityProvider() {
        when(managedProperties.getOrganization()).thenReturn(ImportManagedPropertiesValues.FULL);

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(Map.of(
                "alias", "org-a",
                "domains", List.of(Map.of("name", "a.example", "identityProviderAlias", ""))
        )));

        OrganizationRepresentation existing = organization("org-a-id", "org-a", domain("a.example", false, "corp", true));
        mockExistingOrganization(existing);
        IdentityProviderRepresentation corp = new IdentityProviderRepresentation();
        corp.setAlias("corp");
        when(organizationRepository.getIdentityProviders("test", "org-a-id")).thenReturn(List.of(corp));

        service.doImport(realmImport);

        InOrder order = inOrder(organizationRepository);
        order.verify(organizationRepository).update(eq("test"), any(OrganizationRepresentation.class));
        order.verify(organizationRepository).removeIdentityProvider("test", "org-a-id", "corp");
    }

    @Test
    void doImport_shouldListTheOrganizationsOnlyOnce() {
        when(managedProperties.getOrganization()).thenReturn(ImportManagedPropertiesValues.FULL);
        OrganizationRepresentation orgA = organization("org-a-id", "org-a");
        OrganizationRepresentation orgB = organization("org-b-id", "org-b");
        when(organizationRepository.getAll("test")).thenReturn(List.of(orgA, orgB));
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(orgA);
        when(organizationRepository.getById("test", "org-b-id")).thenReturn(orgB);
        when(organizationRepository.create(eq("test"), any())).thenReturn("org-c-id");
        when(organizationRepository.getById("test", "org-c-id")).thenReturn(organization("org-c-id", "org-c"));

        service.doImport(realmWithOrganizations("org-a", "org-b", "org-c"));

        // search and getByAlias list all organizations, too
        verify(organizationRepository, times(1)).getAll("test");
        verify(organizationRepository, never()).search(anyString(), anyString());
        verify(organizationRepository, never()).getByAlias(anyString(), anyString());
        verify(organizationRepository, times(1)).create(eq("test"), argThat(organization -> "org-c".equals(organization.getAlias())));
        verify(organizationRepository, never()).delete(anyString(), any());
    }

    @Test
    void doImport_fullManaged_shouldDeleteOnlyOmittedOrganizationsAfterTheDeclaredOnes() {
        when(managedProperties.getOrganization()).thenReturn(ImportManagedPropertiesValues.FULL);
        OrganizationRepresentation omitted = organization("omitted-id", "omitted");
        OrganizationRepresentation orgA = organization("org-a-id", "org-a");
        when(organizationRepository.getAll("test")).thenReturn(List.of(omitted, orgA));
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(orgA);
        when(organizationRepository.create(eq("test"), any())).thenReturn("org-b-id");
        when(organizationRepository.getById("test", "org-b-id")).thenReturn(organization("org-b-id", "org-b"));

        service.doImport(realmWithOrganizations("org-a", "org-b"));

        InOrder order = inOrder(organizationRepository);
        order.verify(organizationRepository).create(eq("test"), any());
        order.verify(organizationRepository).getMembers("test", "org-b-id");
        order.verify(organizationRepository).delete("test", omitted);
        verify(organizationRepository, times(1)).delete(anyString(), any());
    }

    // Both ways to delete: Keycloak before 26.5 has no invitations to check
    @ParameterizedTest
    @ValueSource(strings = {"26.0.5", "26.8.2"})
    void doImport_fullManaged_shouldNotDeleteOrganizationsWhenTheImportFails(String keycloakVersion) {
        when(keycloakProvider.getKeycloakVersion()).thenReturn(keycloakVersion);
        when(managedProperties.getOrganization()).thenReturn(ImportManagedPropertiesValues.FULL);
        when(organizationRepository.getAll("test")).thenReturn(List.of(organization("omitted-id", "omitted")));
        ImportProcessingException refused = new ImportProcessingException("Cannot create organization: HTTP 400");
        when(organizationRepository.create(eq("test"), any())).thenThrow(refused);
        RealmImport realmImport = realmWithOrganizations("new-org");

        ImportProcessingException error = assertThrows(ImportProcessingException.class, () -> service.doImport(realmImport));

        assertSame(refused, error);
        verify(organizationRepository, never()).delete(anyString(), any());
    }

    @Test
    void doImport_noDelete_shouldKeepOmittedOrganizations() {
        OrganizationRepresentation orgA = organization("org-a-id", "org-a");
        when(organizationRepository.getAll("test")).thenReturn(List.of(organization("omitted-id", "omitted"), orgA));
        when(organizationRepository.getById("test", "org-a-id")).thenReturn(orgA);

        service.doImport(realmWithOrganizations("org-a"));

        verify(organizationRepository, never()).delete(anyString(), any());
    }

    /** A dry run cannot read a planned organization, which ends the planning, but its plan must show the deletions. */
    @Test
    void doImport_dryRun_shouldPlanDeletionsBeforeAPlannedOrganizationIsRead() {
        when(importConfigProperties.isDryRun()).thenReturn(true);
        when(managedProperties.getOrganization()).thenReturn(ImportManagedPropertiesValues.FULL);
        OrganizationRepresentation omitted = organization("omitted-id", "omitted");
        when(organizationRepository.getAll("test")).thenReturn(List.of(omitted));
        when(organizationRepository.create(eq("test"), any())).thenReturn("dry-run-1");
        when(organizationRepository.getById("test", "dry-run-1")).thenThrow(new NotFoundException());
        RealmImport realmImport = realmWithOrganizations("new-org");

        assertThrows(NotFoundException.class, () -> service.doImport(realmImport));

        verify(organizationRepository, times(1)).delete("test", omitted);
    }

    private static RealmImport realmWithOrganizations(String... aliases) {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(Arrays.stream(aliases).map(alias -> Map.<String, Object>of("alias", alias)).toList());
        return realmImport;
    }

    private void mockExistingOrganization(OrganizationRepresentation existing) {
        when(organizationRepository.getAll("test")).thenReturn(List.of(existing));
        when(organizationRepository.getById("test", existing.getId())).thenReturn(existing);
        when(organizationRepository.getIdentityProviders("test", existing.getId())).thenReturn(Collections.emptyList());
        when(organizationRepository.getMembers("test", existing.getId())).thenReturn(Collections.emptyList());
    }

    private static RealmImport realmWithIdentityProviderLink(
            String organizationAlias,
            String identityProviderAlias,
            boolean autoMembership,
            String membershipType
    ) {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm("test");
        realmImport.setOrganizationsRaw(List.of(organizationWithIdentityProviderLink(
                organizationAlias, identityProviderAlias, autoMembership, membershipType)));
        return realmImport;
    }

    private static Map<String, Object> organizationWithIdentityProviderLink(
            String organizationAlias,
            String identityProviderAlias,
            boolean autoMembership,
            String membershipType
    ) {
        return Map.of(
                "alias", organizationAlias,
                "identityProviders", List.of(Map.of(
                        "alias", identityProviderAlias,
                        "autoMembership", autoMembership,
                        "membershipType", membershipType)));
    }

    private static IdentityProviderRepresentation identityProvider(String alias) {
        IdentityProviderRepresentation identityProvider = new IdentityProviderRepresentation();
        identityProvider.setAlias(alias);
        return identityProvider;
    }

    private static OrganizationIdentityProviderLinkRepresentation identityProviderLink(
            String organizationId,
            boolean autoMembership,
            String membershipType
    ) {
        OrganizationIdentityProviderLinkRepresentation link =
                new OrganizationIdentityProviderLinkRepresentation(organizationId);
        link.setAutoMembership(autoMembership);
        link.setMembershipType(membershipType);
        return link;
    }

    private static OrganizationRepresentation organization(String id, String alias, OrganizationDomainRepresentation... domains) {
        OrganizationRepresentation organization = new OrganizationRepresentation();
        organization.setId(id);
        organization.setAlias(alias);
        for (OrganizationDomainRepresentation domain : domains) {
            organization.addDomain(domain);
        }
        return organization;
    }

    private static RoutedOrganizationDomainRepresentation domain(String name, boolean verified, String idpAlias, Boolean autoRedirect) {
        RoutedOrganizationDomainRepresentation domain = new RoutedOrganizationDomainRepresentation(name);
        domain.setVerified(verified);
        domain.setIdentityProviderAlias(idpAlias);
        domain.setAutoRedirect(autoRedirect);
        return domain;
    }

    private static RoutedOrganizationDomainRepresentation onlyDomain(OrganizationRepresentation organization) {
        assertEquals(1, organization.getDomains().size());
        OrganizationDomainRepresentation domain = organization.getDomains().iterator().next();
        assertNotSame(OrganizationDomainRepresentation.class, domain.getClass(), "domain must carry routing");
        return (RoutedOrganizationDomainRepresentation) domain;
    }
}
