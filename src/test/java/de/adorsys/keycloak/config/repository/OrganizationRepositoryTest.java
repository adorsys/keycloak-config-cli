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

import de.adorsys.keycloak.config.provider.KeycloakProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.resource.OrganizationMembersResource;
import org.keycloak.representations.idm.MemberRepresentation;

import java.util.List;
import java.util.stream.IntStream;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class OrganizationRepositoryTest {

    private static final String REALM = "test-realm";
    private static final String ORGANIZATION_ID = "org-id";

    private OrganizationMembersResource membersResource;
    private OrganizationRepository repository;

    @BeforeEach
    void setUp() {
        RealmRepository realmRepository = mock(RealmRepository.class, RETURNS_DEEP_STUBS);
        membersResource = mock(OrganizationMembersResource.class);
        when(realmRepository.getResource(REALM).organizations().get(ORGANIZATION_ID).members()).thenReturn(membersResource);
        repository = new OrganizationRepository(realmRepository, mock(KeycloakProvider.class));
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
