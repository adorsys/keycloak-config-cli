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

package de.adorsys.keycloak.config.factory;

import de.adorsys.keycloak.config.factory.UsedAuthenticationFlowWorkaroundFactory.UsedAuthenticationFlowWorkaround;
import de.adorsys.keycloak.config.model.RealmImport;
import de.adorsys.keycloak.config.repository.AuthenticationFlowRepository;
import de.adorsys.keycloak.config.repository.ClientRepository;
import de.adorsys.keycloak.config.repository.IdentityProviderRepository;
import de.adorsys.keycloak.config.repository.RealmRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.AuthenticationFlowRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UsedAuthenticationFlowWorkaroundFactoryTest {
    private static final String REALM = "test";
    private static final String CUSTOM_FLOW = "custom first broker login";
    private static final String TEMPORARY_FLOW = "TEMPORARY_CREATED_AUTH_FLOW";

    private RealmRepository realmRepository;
    private AuthenticationFlowRepository authenticationFlowRepository;
    private UsedAuthenticationFlowWorkaround workaround;
    private RealmRepresentation existingRealm;
    private List<String> firstBrokerLoginFlowUpdates;
    private List<AuthenticationFlowRepresentation> topLevelFlows;

    @BeforeEach
    void setUp() {
        // firstBrokerLoginFlow at realm level is only available in Keycloak 24+
        assumeTrue(hasRealmFirstBrokerLoginFlow());

        realmRepository = mock(RealmRepository.class);
        authenticationFlowRepository = mock(AuthenticationFlowRepository.class);
        IdentityProviderRepository identityProviderRepository = mock(IdentityProviderRepository.class);
        ClientRepository clientRepository = mock(ClientRepository.class);

        existingRealm = new RealmRepresentation();
        existingRealm.setRealm(REALM);
        existingRealm.setBrowserFlow("browser");
        setFirstBrokerLoginFlow(existingRealm, CUSTOM_FLOW);
        when(realmRepository.get(REALM)).thenReturn(existingRealm);

        firstBrokerLoginFlowUpdates = new ArrayList<>();
        doAnswer(invocation -> {
            RealmRepresentation realm = invocation.getArgument(0);
            firstBrokerLoginFlowUpdates.add(getFirstBrokerLoginFlow(realm));
            return null;
        }).when(realmRepository).update(any(RealmRepresentation.class));

        topLevelFlows = new ArrayList<>();
        when(authenticationFlowRepository.getTopLevelFlows(REALM)).thenAnswer(invocation -> new ArrayList<>(topLevelFlows));
        doAnswer(invocation -> {
            AuthenticationFlowRepresentation flow = invocation.getArgument(1);
            flow.setId("temporary-flow-id");
            topLevelFlows.add(flow);
            return null;
        }).when(authenticationFlowRepository).createTopLevel(eq(REALM), any(AuthenticationFlowRepresentation.class));
        doAnswer(invocation -> {
            String id = invocation.getArgument(1);
            topLevelFlows.removeIf(flow -> id.equals(flow.getId()));
            return null;
        }).when(authenticationFlowRepository).delete(eq(REALM), anyString());

        RealmImport realmImport = new RealmImport();
        realmImport.setRealm(REALM);

        workaround = new UsedAuthenticationFlowWorkaroundFactory(
                realmRepository, identityProviderRepository, authenticationFlowRepository, clientRepository
        ).buildFor(realmImport);
    }

    private static boolean hasRealmFirstBrokerLoginFlow() {
        try {
            RealmRepresentation.class.getMethod("getFirstBrokerLoginFlow");
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static String getFirstBrokerLoginFlow(RealmRepresentation realm) {
        try {
            return (String) RealmRepresentation.class.getMethod("getFirstBrokerLoginFlow").invoke(realm);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void setFirstBrokerLoginFlow(RealmRepresentation realm, String flowAlias) {
        try {
            RealmRepresentation.class.getMethod("setFirstBrokerLoginFlow", String.class).invoke(realm, flowAlias);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void shouldMoveRealmFirstBrokerLoginFlowToTemporaryFlowAndBack() {
        workaround.disableTopLevelFlowIfNeeded(CUSTOM_FLOW);

        assertEquals(List.of(TEMPORARY_FLOW), firstBrokerLoginFlowUpdates);
        assertEquals("browser", existingRealm.getBrowserFlow());

        workaround.resetFlowIfNeeded();

        assertEquals(List.of(TEMPORARY_FLOW, CUSTOM_FLOW), firstBrokerLoginFlowUpdates);
        verify(authenticationFlowRepository).delete(REALM, "temporary-flow-id");
    }

    @Test
    void shouldNotTouchRealmFirstBrokerLoginFlowBoundToAnotherFlow() {
        workaround.disableTopLevelFlowIfNeeded("some other flow");
        workaround.resetFlowIfNeeded();

        assertEquals(CUSTOM_FLOW, getFirstBrokerLoginFlow(existingRealm));
        verify(realmRepository, never()).update(any(RealmRepresentation.class));
        verify(authenticationFlowRepository, never()).createTopLevel(anyString(), any());
    }

    @Test
    void shouldKeepTemporaryFlowWhileRealmFirstBrokerLoginFlowStillUsesIt() {
        setFirstBrokerLoginFlow(existingRealm, TEMPORARY_FLOW);

        workaround.resetFlowIfNeeded();

        verify(authenticationFlowRepository, never()).delete(anyString(), anyString());
    }
}
