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
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.resource.ClientsResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;

import java.io.IOException;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;

class ImportClientRolesWithManyClientsIT extends AbstractImportIT {
    private static final String REALM_NAME = "realmWithManyClients";
    private static final String CLIENT_ID = "zz-last-client";
    // More than one page of 100 clients, so that zz-last-client is only returned on a later page
    private static final int FILLER_CLIENTS = 150;

    ImportClientRolesWithManyClientsIT() {
        this.resourcePath = "import-files/roles";
    }

    @Test
    @Order(0)
    void shouldCreateClientRolesOfClientOnSecondPage() throws IOException {
        doImport("87.1_create_realm_with_client_roles_on_second_client_page.json");

        ClientsResource clients = keycloakProvider.getInstance().realm(REALM_NAME).clients();
        for (int i = 0; i < FILLER_CLIENTS; i++) {
            ClientRepresentation client = new ClientRepresentation();
            client.setClientId(String.format("filler-client-%03d", i));
            try (Response response = clients.create(client)) {
                assertThat(response.getStatus(), is(201));
            }
        }

        assertThat(clientRoleNames(), contains("kept_role", "removed_role"));
    }

    @Test
    @Order(1)
    void shouldDeleteClientRoleOfClientOnSecondPage() throws IOException {
        doImport("87.2_update_realm__remove_client_role_on_second_client_page.json");

        assertThat(clientRoleNames(), contains("kept_role"));
    }

    private List<String> clientRoleNames() {
        ClientsResource clients = keycloakProvider.getInstance().realm(REALM_NAME).clients();
        String id = clients.findByClientId(CLIENT_ID).get(0).getId();
        return clients.get(id).roles().list().stream()
                .map(RoleRepresentation::getName)
                .sorted()
                .toList();
    }
}
