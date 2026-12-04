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

import de.adorsys.keycloak.config.provider.KeycloakProvider;
import de.adorsys.keycloak.config.resource.IdentityProviderInstancesResource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.keycloak.representations.idm.IdentityProviderRepresentation;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdentityProviderRepositoryTest {

    private static final String REALM = "test-realm";
    private static final int PAGE_SIZE = IdentityProviderRepository.PAGE_SIZE;

    @Mock
    private RealmRepository realmRepository;
    @Mock
    private KeycloakProvider keycloakProvider;
    @Mock
    private IdentityProviderInstancesResource instances;

    private IdentityProviderRepository repository;

    @BeforeEach
    void setUp() {
        repository = new IdentityProviderRepository(realmRepository, keycloakProvider);
        when(keycloakProvider.getCustomApiProxy(IdentityProviderInstancesResource.class)).thenReturn(instances);
    }

    @Test
    void getAll_shouldReadIdentityProvidersBeyondTheFirstPage() {
        when(instances.getPage(REALM, 0, PAGE_SIZE)).thenReturn(idps(0, PAGE_SIZE));
        when(instances.getPage(REALM, PAGE_SIZE, PAGE_SIZE)).thenReturn(idps(PAGE_SIZE, 5));

        List<IdentityProviderRepresentation> result = repository.getAll(REALM);

        assertThat(result).hasSize(PAGE_SIZE + 5);
        assertThat(result).extracting(IdentityProviderRepresentation::getAlias)
                .contains("idp-0", "idp-99", "idp-100", "idp-104")
                .doesNotHaveDuplicates();
        verify(instances, never()).getPage(REALM, 2 * PAGE_SIZE, PAGE_SIZE);
        verifyNoInteractions(realmRepository);
    }

    @Test
    void getAll_shouldRequestAnEmptyPageWhenTheLastPageIsFull() {
        when(instances.getPage(REALM, 0, PAGE_SIZE)).thenReturn(idps(0, PAGE_SIZE));
        when(instances.getPage(REALM, PAGE_SIZE, PAGE_SIZE)).thenReturn(List.of());

        assertThat(repository.getAll(REALM)).hasSize(PAGE_SIZE);
        verify(instances, times(2)).getPage(anyString(), anyInt(), anyInt());
    }

    @Test
    void getAll_shouldStopWhenTheServerIgnoresPaging() {
        // an old server without paging returns the full list for every page
        List<IdentityProviderRepresentation> all = idps(0, PAGE_SIZE);
        when(instances.getPage(anyString(), anyInt(), anyInt())).thenReturn(all);

        assertThat(repository.getAll(REALM)).hasSize(PAGE_SIZE);
        verify(instances, times(2)).getPage(anyString(), anyInt(), anyInt());
    }

    @Test
    void getAll_shouldReturnAnEmptyListForARealmWithoutIdentityProviders() {
        when(instances.getPage(REALM, 0, PAGE_SIZE)).thenReturn(List.of());

        assertThat(repository.getAll(REALM)).isEmpty();
    }

    private static List<IdentityProviderRepresentation> idps(int start, int count) {
        return IntStream.range(start, start + count).mapToObj(i -> {
            IdentityProviderRepresentation idp = new IdentityProviderRepresentation();
            idp.setAlias("idp-" + i);
            idp.setInternalId("internal-" + i);
            return idp;
        }).toList();
    }
}
