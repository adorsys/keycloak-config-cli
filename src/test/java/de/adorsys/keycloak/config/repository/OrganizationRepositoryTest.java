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

import de.adorsys.keycloak.config.exception.ImportProcessingException;
import de.adorsys.keycloak.config.provider.KeycloakProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.keycloak.admin.client.resource.OrganizationIdentityProvidersResource;
import org.keycloak.admin.client.resource.OrganizationMembersResource;
import org.keycloak.admin.client.resource.OrganizationResource;
import org.keycloak.admin.client.resource.OrganizationsResource;
import org.keycloak.representations.idm.MemberRepresentation;
import org.keycloak.representations.idm.OrganizationRepresentation;

import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class OrganizationRepositoryTest {

    private static final String REALM = "test-realm";
    private static final String ORGANIZATION_ID = "org-id";

    private OrganizationsResource organizationsResource;
    private OrganizationResource organizationResource;
    private OrganizationMembersResource membersResource;
    private OrganizationIdentityProvidersResource identityProvidersResource;
    private OrganizationRepository repository;

    @BeforeEach
    void setUp() {
        RealmRepository realmRepository = mock(RealmRepository.class, RETURNS_DEEP_STUBS);
        organizationsResource = mock(OrganizationsResource.class);
        organizationResource = mock(OrganizationResource.class);
        membersResource = mock(OrganizationMembersResource.class);
        identityProvidersResource = mock(OrganizationIdentityProvidersResource.class);
        when(realmRepository.getResource(REALM).organizations()).thenReturn(organizationsResource);
        when(organizationsResource.get(ORGANIZATION_ID)).thenReturn(organizationResource);
        when(organizationResource.members()).thenReturn(membersResource);
        when(organizationResource.identityProviders()).thenReturn(identityProvidersResource);
        repository = new OrganizationRepository(realmRepository, mock(KeycloakProvider.class));
    }

    @ParameterizedTest
    @CsvSource({
            // organizations, expected requests: a full last page is followed by an empty one
            "0,   1",
            "11,  1",
            "100, 2",
            "200, 3",
            "205, 3",
    })
    void getAll_shouldReadAllPages(int total, int expectedRequests) {
        // OrganizationRepository pages with list(first, max) and its legacy variant with search(null, null, first, max),
        // so the mock answers any call by its last two arguments. Without paging parameters only 10 are returned.
        AtomicInteger requests = new AtomicInteger();
        OrganizationsResource pagedResource = mock(OrganizationsResource.class, invocation -> {
            requests.incrementAndGet();
            Object[] arguments = invocation.getArguments();
            int first = arguments.length < 2 ? 0 : (Integer) arguments[arguments.length - 2];
            int max = arguments.length < 2 ? 10 : (Integer) arguments[arguments.length - 1];
            return organizations(first, Math.max(0, Math.min(max, total - first)));
        });
        RealmRepository realmRepository = mock(RealmRepository.class, RETURNS_DEEP_STUBS);
        when(realmRepository.getResource(REALM).organizations()).thenReturn(pagedResource);
        OrganizationRepository pagedRepository = new OrganizationRepository(realmRepository, mock(KeycloakProvider.class));

        List<String> aliases = pagedRepository.getAll(REALM).stream().map(OrganizationRepresentation::getAlias).toList();

        assertThat(aliases, is(organizations(0, total).stream().map(OrganizationRepresentation::getAlias).toList()));
        assertThat(requests.get(), is(expectedRequests));
    }

    @Test
    void getMembers_shouldReadAllPages() {
        when(membersResource.search(null, null, 0, 100)).thenReturn(members(0, 100));
        when(membersResource.search(null, null, 100, 100)).thenReturn(members(100, 100));
        when(membersResource.search(null, null, 200, 100)).thenReturn(members(200, 5));

        List<MemberRepresentation> members = repository.getMembers(REALM, ORGANIZATION_ID);

        assertThat(members, hasSize(205));
        assertThat(members.get(204).getUsername(), is("member-204"));
    }

    @Test
    void getMembers_shouldStopAfterAnEmptyPageWhenTheLastPageIsFull() {
        when(membersResource.search(null, null, 0, 100)).thenReturn(members(0, 100));
        when(membersResource.search(null, null, 100, 100)).thenReturn(List.of());

        List<MemberRepresentation> members = repository.getMembers(REALM, ORGANIZATION_ID);

        assertThat(members, hasSize(100));
        verify(membersResource).search(null, null, 0, 100);
        verify(membersResource).search(null, null, 100, 100);
        verifyNoMoreInteractions(membersResource);
    }

    @Test
    void addMember_shouldAcceptAnExistingMembership() {
        Response response = response(409, "{\"errorMessage\":\"User is already a member of the organization.\"}");
        when(membersResource.addMember("user-id")).thenReturn(response);

        repository.addMember(REALM, ORGANIZATION_ID, "user-id");

        verify(response).close();
    }

    @Test
    void addMember_shouldFailWithKeycloaksError() {
        Response response = response(400, "{\"errorMessage\":\"invalid user\"}");
        when(membersResource.addMember("user-id")).thenReturn(response);

        ImportProcessingException error = assertThrows(ImportProcessingException.class,
                () -> repository.addMember(REALM, ORGANIZATION_ID, "user-id"));

        assertThat(error.getMessage(), is("Cannot add user 'user-id' to organization 'org-id' in realm 'test-realm': "
                + "HTTP 400 {\"errorMessage\":\"invalid user\"}"));
    }

    @Test
    void addIdentityProvider_shouldAcceptAnExistingLink() {
        Response response = response(409, "");
        when(identityProvidersResource.addIdentityProvider("idp")).thenReturn(response);

        repository.addIdentityProvider(REALM, ORGANIZATION_ID, "idp");
    }

    @Test
    void addIdentityProvider_shouldFailWhenTheIdentityProviderDoesNotExist() {
        Response response = response(400, "{\"errorMessage\":\"Identity provider not found with the given alias\"}");
        when(identityProvidersResource.addIdentityProvider("missing-idp")).thenReturn(response);

        ImportProcessingException error = assertThrows(ImportProcessingException.class,
                () -> repository.addIdentityProvider(REALM, ORGANIZATION_ID, "missing-idp"));

        assertThat(error.getMessage(), containsString("link identity provider 'missing-idp' to organization 'org-id'"));
        assertThat(error.getMessage(), containsString("HTTP 400"));
    }

    @Test
    void update_shouldFailWhenKeycloakRefusesTheChange() {
        Response response = response(409, "{\"errorMessage\":\"A organization with the same name already exists.\"}");
        when(organizationResource.update(any())).thenReturn(response);
        OrganizationRepresentation organization = new OrganizationRepresentation();
        organization.setId(ORGANIZATION_ID);
        organization.setAlias("acme");

        ImportProcessingException error = assertThrows(ImportProcessingException.class,
                () -> repository.update(REALM, organization));

        assertThat(error.getMessage(), containsString("update organization 'acme' in realm 'test-realm': HTTP 409"));
    }

    @Test
    void create_shouldFailWithTheOrganizationAndKeycloaksError() {
        Response response = response(409, "{\"errorMessage\":\"Domain acme.com is already linked to another organization\"}");
        when(organizationsResource.create(any())).thenReturn(response);
        OrganizationRepresentation organization = new OrganizationRepresentation();
        organization.setAlias("acme");

        ImportProcessingException error = assertThrows(ImportProcessingException.class,
                () -> repository.create(REALM, organization));

        assertThat(error.getMessage(), containsString("Cannot create organization 'acme' in realm 'test-realm'"));
    }

    private static Response response(int status, String body) {
        Response response = mock(Response.class);
        when(response.getStatus()).thenReturn(status);
        when(response.getStatusInfo()).thenReturn(Response.Status.fromStatusCode(status));
        when(response.readEntity(String.class)).thenReturn(body);
        return response;
    }

    private static List<OrganizationRepresentation> organizations(int from, int count) {
        return IntStream.range(from, from + count)
                .mapToObj(i -> {
                    OrganizationRepresentation organization = new OrganizationRepresentation();
                    organization.setAlias(String.format("organization-%03d", i));
                    return organization;
                })
                .toList();
    }

    private static List<MemberRepresentation> members(int from, int count) {
        return IntStream.range(from, from + count)
                .mapToObj(i -> {
                    MemberRepresentation member = new MemberRepresentation();
                    member.setUsername(String.format("member-%03d", i));
                    return member;
                })
                .toList();
    }
}
