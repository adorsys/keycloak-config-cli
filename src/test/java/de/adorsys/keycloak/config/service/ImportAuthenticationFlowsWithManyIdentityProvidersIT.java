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

import de.adorsys.keycloak.config.AbstractImportIT;
import de.adorsys.keycloak.config.repository.IdentityProviderRepository;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.AuthenticationFlowRepresentation;
import org.keycloak.representations.idm.IdentityProviderRepresentation;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

/**
 * Keycloak pages the identity provider listing (100 entries by default). Recreating a top-level flow must
 * temporarily unbind it from every identity provider using it, not only from those on the first page.
 */
class ImportAuthenticationFlowsWithManyIdentityProvidersIT extends AbstractImportIT {
    private static final String REALM_NAME = "realmWithFlowUsedByManyIdentityProviders";
    private static final String FLOW_ALIAS = "my-broker-login";
    private static final int IDENTITY_PROVIDER_COUNT = 105;

    @Autowired
    private IdentityProviderRepository identityProviderRepository;

    ImportAuthenticationFlowsWithManyIdentityProvidersIT() {
        this.resourcePath = "import-files/auth-flows-many-identity-providers";
    }

    @Test
    @Order(0)
    void shouldReturnAllIdentityProvidersBeyondFirstPage() throws IOException {
        doImport("00_create_realm_with_custom_broker-login-flow.json");

        for (int i = 0; i < IDENTITY_PROVIDER_COUNT; i++) {
            identityProviderRepository.create(REALM_NAME, identityProvider(String.format("oidc-%03d", i)));
        }

        List<IdentityProviderRepresentation> identityProviders = identityProviderRepository.getAll(REALM_NAME);

        assertThat(identityProviders, hasSize(IDENTITY_PROVIDER_COUNT));
        assertThat(identityProviders, everyItem(hasProperty("firstBrokerLoginFlowAlias", is(FLOW_ALIAS))));
        assertThat(identityProviders, everyItem(hasProperty("postBrokerLoginFlowAlias", is(FLOW_ALIAS))));
    }

    @Test
    @Order(1)
    void shouldRecreateTopLevelFlowUsedByMoreIdentityProvidersThanOnePage() throws IOException {
        // This import file has no identityProviders key, so full-managed deletion is skipped and the
        // identity providers survive for the assertions below. Adding that key would delete them.
        doImport("01_update_realm__change_custom_broker-login-flow.json");

        AuthenticationFlowRepresentation flow = keycloakProvider.getInstance().realm(REALM_NAME).flows().getFlows()
                .stream()
                .filter(f -> FLOW_ALIAS.equals(f.getAlias()))
                .findFirst()
                .orElseThrow();
        assertThat(flow.getDescription(), is("custom changed broker login"));

        List<IdentityProviderRepresentation> identityProviders = identityProviderRepository.getAll(REALM_NAME);

        assertThat(identityProviders, hasSize(IDENTITY_PROVIDER_COUNT));
        assertThat(identityProviders, everyItem(hasProperty("firstBrokerLoginFlowAlias", is(FLOW_ALIAS))));
        assertThat(identityProviders, everyItem(hasProperty("postBrokerLoginFlowAlias", is(FLOW_ALIAS))));
    }

    @Test
    @Order(2)
    void shouldDeleteIdentityProvidersBeyondFirstPageMissingInImport() throws IOException {
        doImport("02_update_realm__keep_single_identity_provider.json");

        List<IdentityProviderRepresentation> identityProviders = identityProviderRepository.getAll(REALM_NAME);

        assertThat(identityProviders, hasSize(1));
        assertThat(identityProviders.get(0).getAlias(), is("oidc-000"));
    }

    private static IdentityProviderRepresentation identityProvider(String alias) {
        IdentityProviderRepresentation identityProvider = new IdentityProviderRepresentation();
        identityProvider.setAlias(alias);
        identityProvider.setProviderId("oidc");
        identityProvider.setEnabled(true);
        identityProvider.setFirstBrokerLoginFlowAlias(FLOW_ALIAS);
        identityProvider.setPostBrokerLoginFlowAlias(FLOW_ALIAS);
        identityProvider.setConfig(Map.of(
                "clientId", "example-client-id",
                "clientSecret", "example-client-secret",
                "authorizationUrl", "https://example.com/protocol/openid-connect/auth",
                "tokenUrl", "https://example.com/protocol/openid-connect/token",
                "clientAuthMethod", "client_secret_post",
                "syncMode", "IMPORT"
        ));
        return identityProvider;
    }
}
