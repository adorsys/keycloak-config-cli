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

package de.adorsys.keycloak.config.repository;

import de.adorsys.keycloak.config.exception.KeycloakRepositoryException;
import de.adorsys.keycloak.config.model.OrganizationInvitationOrganizationRepresentation;
import de.adorsys.keycloak.config.provider.KeycloakProvider;
import de.adorsys.keycloak.config.resource.OrganizationInvitationResource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.ClientRepresentation;

import jakarta.ws.rs.core.Response;

import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrganizationInvitationRepositoryTest {

    private KeycloakProvider keycloakProvider;
    private OrganizationInvitationResource resource;
    private OrganizationInvitationRepository repository;

    @BeforeEach
    void setUp() {
        keycloakProvider = mock(KeycloakProvider.class, RETURNS_DEEP_STUBS);
        resource = mock(OrganizationInvitationResource.class);
        when(keycloakProvider.getCustomApiProxy(OrganizationInvitationResource.class)).thenReturn(resource);
        repository = new OrganizationInvitationRepository(keycloakProvider);
    }

    @Test
    void shouldSendClientIdentifierWithInvitation() {
        Response response = response(Response.Status.Family.SUCCESSFUL, 204, "");
        when(resource.inviteUser(
                "invitation-operations", "org-id", "member@example.com", "New", "Member", "account-console"))
                .thenReturn(response);

        repository.invite(
                "invitation-operations",
                "org-id",
                "member@example.com",
                "New",
                "Member",
                "account-console");

        verify(response).close();
    }

    @Test
    void shouldExposeKeycloakFailureAsOperationFailure() {
        Response response = response(
                Response.Status.Family.SERVER_ERROR,
                500,
                "Failed to send invite email");
        when(resource.inviteUser(
                "invitation-operations", "org-id", "member@example.com", "New", "Member", null))
                .thenReturn(response);

        KeycloakRepositoryException error = assertThrows(
                KeycloakRepositoryException.class,
                () -> repository.invite(
                        "invitation-operations",
                        "org-id",
                        "member@example.com",
                        "New",
                        "Member",
                        null));

        assertThat(error.getMessage(), containsString("status=500"));
        assertThat(error.getMessage(), containsString("Failed to send invite email"));
        verify(response).close();
    }

    @Test
    void shouldResolveOrganizationByAliasWithoutUsingNameSearch() {
        OrganizationInvitationOrganizationRepresentation organization = organization("org-id", "invitation-team");
        when(resource.searchOrganizations("invitation-operations", null, false, 0, 100))
                .thenReturn(List.of(organization));

        OrganizationInvitationOrganizationRepresentation result = repository.getOrganization(
                "invitation-operations", "invitation-team");

        assertThat(result.getId(), is("org-id"));
    }

    @Test
    void shouldSearchSubsequentOrganizationPagesByAlias() {
        List<OrganizationInvitationOrganizationRepresentation> firstPage = new ArrayList<>();
        for (int index = 0; index < 100; index++) {
            firstPage.add(organization("org-" + index, "other-" + index));
        }
        OrganizationInvitationOrganizationRepresentation matchingOrganization =
                organization("matching-org", "invitation-team");
        when(resource.searchOrganizations("invitation-operations", null, false, 0, 100))
                .thenReturn(firstPage);
        when(resource.searchOrganizations("invitation-operations", null, false, 100, 100))
                .thenReturn(List.of(matchingOrganization));

        OrganizationInvitationOrganizationRepresentation result = repository.getOrganization(
                "invitation-operations", "invitation-team");

        assertThat(result.getId(), is("matching-org"));
    }

    @Test
    void shouldRejectMissingInvitationClient() {
        when(keycloakProvider.getInstance().realm("invitation-operations").clients()
                .findByClientId("missing-client"))
                .thenReturn(List.of());

        KeycloakRepositoryException error = assertThrows(
                KeycloakRepositoryException.class,
                () -> repository.validateClient("invitation-operations", "missing-client"));

        assertThat(error.getMessage(), is(
                "Client 'missing-client' not found in realm 'invitation-operations'"));
    }

    @Test
    void shouldRejectDisabledInvitationClient() {
        ClientRepresentation client = new ClientRepresentation();
        client.setEnabled(false);
        when(keycloakProvider.getInstance().realm("invitation-operations").clients()
                .findByClientId("disabled-client"))
                .thenReturn(List.of(client));

        KeycloakRepositoryException error = assertThrows(
                KeycloakRepositoryException.class,
                () -> repository.validateClient("invitation-operations", "disabled-client"));

        assertThat(error.getMessage(), is(
                "Client 'disabled-client' is disabled in realm 'invitation-operations'"));
    }

    private static OrganizationInvitationOrganizationRepresentation organization(String id, String alias) {
        OrganizationInvitationOrganizationRepresentation organization =
                new OrganizationInvitationOrganizationRepresentation();
        organization.setId(id);
        organization.setAlias(alias);
        return organization;
    }

    private static Response response(Response.Status.Family family, int status, String body) {
        Response response = mock(Response.class);
        Response.StatusType statusType = mock(Response.StatusType.class);
        when(response.getStatusInfo()).thenReturn(statusType);
        when(statusType.getFamily()).thenReturn(family);
        when(response.getStatus()).thenReturn(status);
        when(response.hasEntity()).thenReturn(!body.isBlank());
        when(response.readEntity(String.class)).thenReturn(body);
        return response;
    }
}
