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

package de.adorsys.keycloak.config.repository;

import de.adorsys.keycloak.config.exception.ImportProcessingException;
import de.adorsys.keycloak.config.provider.KeycloakProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.keycloak.admin.client.resource.OrganizationIdentityProvidersResource;
import org.keycloak.admin.client.resource.OrganizationMembersResource;
import org.keycloak.admin.client.resource.OrganizationResource;
import org.keycloak.admin.client.resource.OrganizationsResource;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.MemberRepresentation;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.stream.IntStream;

import jakarta.ws.rs.core.Response;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrganizationRepositoryTest {

    private static final String REALM = "test-realm";
    private static final String ORG_ID = "org-id";

    @Mock
    private RealmRepository realmRepository;
    @Mock
    private KeycloakProvider keycloakProvider;
    @Mock
    private RealmResource realmResource;
    @Mock
    private OrganizationsResource organizationsResource;
    @Mock
    private OrganizationResource organizationResource;
    @Mock
    private OrganizationMembersResource membersResource;

    private OrganizationRepository repository;

    @BeforeEach
    void setUp() {
        repository = new OrganizationRepository(realmRepository, keycloakProvider);
        when(realmRepository.getResource(REALM)).thenReturn(realmResource);
        when(realmResource.organizations()).thenReturn(organizationsResource);
        when(organizationsResource.get(ORG_ID)).thenReturn(organizationResource);
    }

    @Test
    void getMembers_shouldReadAllPages() {
        when(organizationResource.members()).thenReturn(membersResource);
        when(membersResource.search(null, null, 0, 100)).thenReturn(members(0, 100));
        when(membersResource.search(null, null, 100, 100)).thenReturn(members(100, 5));

        List<MemberRepresentation> result = repository.getMembers(REALM, ORG_ID);

        assertThat(result).hasSize(105);
        assertThat(result.get(104).getUsername()).isEqualTo("user-104");
        verify(membersResource, never()).getAll();
    }

    @Test
    void getMembers_shouldRequestNextPageWhenPageIsFull() {
        when(organizationResource.members()).thenReturn(membersResource);
        when(membersResource.search(null, null, 0, 100)).thenReturn(members(0, 100));
        when(membersResource.search(null, null, 100, 100)).thenReturn(List.of());

        assertThat(repository.getMembers(REALM, ORG_ID)).hasSize(100);
    }

    @Test
    void addMember_shouldThrowOnErrorResponse() {
        when(organizationResource.members()).thenReturn(membersResource);
        when(membersResource.addMember("user-id")).thenReturn(Response.status(409).entity("already a member").build());

        assertThatThrownBy(() -> repository.addMember(REALM, ORG_ID, "user-id"))
                .isInstanceOf(ImportProcessingException.class)
                .hasMessageContaining("409");
    }

    @Test
    void addIdentityProvider_shouldThrowOnErrorResponse(
            @Mock OrganizationIdentityProvidersResource identityProvidersResource
    ) {
        when(organizationResource.identityProviders()).thenReturn(identityProvidersResource);
        when(identityProvidersResource.addIdentityProvider("missing-idp")).thenReturn(Response.status(404).build());

        assertThatThrownBy(() -> repository.addIdentityProvider(REALM, ORG_ID, "missing-idp"))
                .isInstanceOf(ImportProcessingException.class)
                .hasMessageContaining("missing-idp")
                .hasMessageContaining("404");
    }

    @Test
    void addMember_shouldAcceptSuccessResponse() {
        when(organizationResource.members()).thenReturn(membersResource);
        when(membersResource.addMember("user-id")).thenReturn(Response.status(201).build());

        repository.addMember(REALM, ORG_ID, "user-id");

        verify(membersResource).addMember("user-id");
    }

    private static List<MemberRepresentation> members(int start, int count) {
        return IntStream.range(start, start + count)
                .mapToObj(i -> {
                    MemberRepresentation member = new MemberRepresentation();
                    member.setUsername("user-" + i);
                    return member;
                })
                .toList();
    }
}
