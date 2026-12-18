/*-
 * ---license-start
 * keycloak-config-cli
 * ---
 * Copyright (C) 2017 - 2026 adorsys GmbH & Co. KG @ https://adorsys.com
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
import de.adorsys.keycloak.config.model.OrganizationInvitationOperation;
import de.adorsys.keycloak.config.model.OrganizationInvitationOrganizationRepresentation;
import de.adorsys.keycloak.config.model.OrganizationInvitationRepresentation;
import de.adorsys.keycloak.config.model.OrganizationInvitationRequest;
import de.adorsys.keycloak.config.repository.OrganizationInvitationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static de.adorsys.keycloak.config.model.OrganizationInvitationRepresentation.Status.EXPIRED;
import static de.adorsys.keycloak.config.model.OrganizationInvitationRepresentation.Status.PENDING;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrganizationInvitationServiceTest {

    private static final String REALM = "invitation-operations";
    private static final String ORGANIZATION_ID = "org-id";

    @TempDir
    private Path lockDirectory;

    private OrganizationInvitationRepository repository;
    private OrganizationInvitationService service;

    @BeforeEach
    void setUp() {
        repository = mock(OrganizationInvitationRepository.class);
        service = new OrganizationInvitationService(repository, new OrganizationInvitationLock(lockDirectory.toString()));

        when(repository.getKeycloakVersion()).thenReturn("26.8.2");
        when(repository.organizationsEnabled(REALM)).thenReturn(true);
        when(repository.getOrganization(REALM, "acme")).thenReturn(organization(true));
    }

    @Test
    void shouldCreateNewInvitationOnce() {
        OrganizationInvitationRequest request = request(" New.Member@Example.com ", null);

        OrganizationInvitationService.Result result = service.execute(operation(request));

        assertThat(result.created(), is(1));
        assertThat(result.skipped(), is(0));
        verify(repository).invite(
                REALM,
                ORGANIZATION_ID,
                "new.member@example.com",
                "New",
                "Member",
                "account-console");
        verify(repository).validateClient(REALM, "account-console");
    }

    @Test
    void shouldCreateWithDefaultClientOnKeycloak26_5() {
        when(repository.getKeycloakVersion()).thenReturn("26.5.5");
        OrganizationInvitationRequest request = request("new.member@example.com", null, null);

        OrganizationInvitationService.Result result = service.execute(operation(request));

        assertThat(result.created(), is(1));
        verify(repository).invite(
                REALM, ORGANIZATION_ID, "new.member@example.com", "New", "Member", null);
        verify(repository, never()).validateClient(REALM, null);
    }

    @Test
    void shouldRejectClientSelectionBeforeKeycloak26_8() {
        when(repository.getKeycloakVersion()).thenReturn("26.7.4");

        KeycloakRepositoryException error = assertThrows(
                KeycloakRepositoryException.class,
                () -> service.execute(operation(request("member@example.com", null))));

        assertThat(error.getMessage(), startsWith(
                "Selecting an invitation client requires Keycloak 26.8.0"));
        verify(repository).validateClient(REALM, "account-console");
        verify(repository, never()).isMember(REALM, ORGANIZATION_ID, "member@example.com");
    }

    @Test
    void shouldValidateEveryClientBeforeSendingAnyInvitation() {
        OrganizationInvitationOperation batch = new OrganizationInvitationOperation(REALM, "acme", List.of(
                request("first@example.com", null),
                request("second@example.com", null, "missing-client")));
        doThrow(new KeycloakRepositoryException("Client 'missing-client' not found"))
                .when(repository).validateClient(REALM, "missing-client");

        KeycloakRepositoryException error = assertThrows(KeycloakRepositoryException.class,
                () -> service.execute(batch));

        assertThat(error.getMessage(), is("Client 'missing-client' not found"));
        verify(repository).validateClient(REALM, "account-console");
        verify(repository, never()).invite(
                REALM, ORGANIZATION_ID, "first@example.com", "New", "Member", "account-console");
    }

    @Test
    void shouldSkipPendingInvitationByDefault() {
        when(repository.findInvitation(REALM, ORGANIZATION_ID, "member@example.com"))
                .thenReturn(invitation(PENDING));

        OrganizationInvitationService.Result result = service.execute(
                operation(request("member@example.com", null)));

        assertThat(result.created(), is(0));
        assertThat(result.skipped(), is(1));
        verify(repository, never()).invite(
                REALM, ORGANIZATION_ID, "member@example.com", "New", "Member", "account-console");
    }

    @Test
    void shouldSkipExpiredInvitationByDefault() {
        when(repository.findInvitation(REALM, ORGANIZATION_ID, "member@example.com"))
                .thenReturn(invitation(EXPIRED));

        OrganizationInvitationService.Result result = service.execute(
                operation(request("member@example.com", null)));

        assertThat(result.created(), is(0));
        assertThat(result.skipped(), is(1));
        verify(repository, never()).invite(
                REALM, ORGANIZATION_ID, "member@example.com", "New", "Member", "account-console");
    }

    @Test
    void shouldSkipExistingOrganizationMember() {
        when(repository.isMember(REALM, ORGANIZATION_ID, "member@example.com")).thenReturn(true);

        OrganizationInvitationService.Result result = service.execute(
                operation(request("member@example.com", null)));

        assertThat(result.created(), is(0));
        assertThat(result.skipped(), is(1));
        verify(repository, never()).findInvitation(REALM, ORGANIZATION_ID, "member@example.com");
    }

    @Test
    void shouldRejectUnsupportedKeycloakVersionBeforeReadingRealm() {
        when(repository.getKeycloakVersion()).thenReturn("26.4.0");

        KeycloakRepositoryException error = assertThrows(
                KeycloakRepositoryException.class,
                () -> service.execute(operation(request("member@example.com", null))));

        assertThat(error.getMessage(), startsWith("Organization invitations require Keycloak 26.5.0"));
        verify(repository, never()).organizationsEnabled(REALM);
    }

    @Test
    void shouldRejectDisabledRealmOrganizations() {
        when(repository.organizationsEnabled(REALM)).thenReturn(false);

        KeycloakRepositoryException error = assertThrows(
                KeycloakRepositoryException.class,
                () -> service.execute(operation(request("member@example.com", null))));

        assertThat(error.getMessage(), is("Organizations are disabled in realm 'invitation-operations'"));
    }

    @Test
    void shouldRejectDisabledOrganization() {
        when(repository.getOrganization(REALM, "acme")).thenReturn(organization(false));

        KeycloakRepositoryException error = assertThrows(
                KeycloakRepositoryException.class,
                () -> service.execute(operation(request("member@example.com", null))));

        assertThat(error.getMessage(), is(
                "Organization 'acme' is disabled in realm 'invitation-operations'"));
    }

    private static OrganizationInvitationOperation operation(OrganizationInvitationRequest request) {
        return new OrganizationInvitationOperation(REALM, "acme", List.of(request));
    }

    private static OrganizationInvitationRequest request(
            String email,
            OrganizationInvitationRequest.ExpiredInvitationPolicy expired
    ) {
        return request(email, expired, "account-console");
    }

    private static OrganizationInvitationRequest request(
            String email,
            OrganizationInvitationRequest.ExpiredInvitationPolicy expired,
            String clientId
    ) {
        return new OrganizationInvitationRequest(
                email, "New", "Member", clientId, null, expired);
    }

    private static OrganizationInvitationOrganizationRepresentation organization(boolean enabled) {
        OrganizationInvitationOrganizationRepresentation organization =
                new OrganizationInvitationOrganizationRepresentation();
        organization.setId(ORGANIZATION_ID);
        organization.setAlias("acme");
        organization.setEnabled(enabled);
        return organization;
    }

    private static OrganizationInvitationRepresentation invitation(
            OrganizationInvitationRepresentation.Status status
    ) {
        OrganizationInvitationRepresentation invitation = new OrganizationInvitationRepresentation();
        invitation.setEmail("member@example.com");
        invitation.setStatus(status);
        return invitation;
    }
}
