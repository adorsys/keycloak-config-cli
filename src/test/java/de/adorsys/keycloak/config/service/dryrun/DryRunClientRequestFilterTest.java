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

package de.adorsys.keycloak.config.service.dryrun;

import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.ClientRepresentation;
import org.mockito.ArgumentCaptor;

import java.net.URI;

import jakarta.ws.rs.client.ClientRequestContext;
import jakarta.ws.rs.core.Response;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DryRunClientRequestFilterTest {
    private static final String BASE = "https://keycloak.example.test/auth";
    private final DryRunPlan plan = new DryRunPlan();
    private final DryRunClientRequestFilter filter = new DryRunClientRequestFilter(BASE, "ops", plan);

    @Test
    void shouldBlockAdminWritesAndRecordOnlyAnIdentifier() {
        var client = new ClientRepresentation();
        client.setClientId("demo");
        client.setName("Demo application");
        client.setSecret("secret-should-never-appear-in-the-plan");
        var request = request("POST", BASE + "/admin/realms/dev%2Bops/clients");
        when(request.getEntity()).thenReturn(client);

        filter.filter(request);

        var response = ArgumentCaptor.forClass(Response.class);
        verify(request).abortWith(response.capture());
        try (var blocked = response.getValue()) {
            assertEquals(201, blocked.getStatus());
            assertTrue(blocked.getLocation().getPath().endsWith("/dry-run-1"));
        }
        var change = plan.getChanges().get(0);
        assertEquals("dev+ops", change.getRealm());
        assertEquals("clientId=demo", change.getDetail());
        assertFalse(change.toString().contains(client.getSecret()));
    }

    @Test
    void shouldAllowAdminReadsPartialExportAndLoginRealmTokenRequests() {
        var read = request("GET", BASE + "/admin/realms/dev");
        var export = request("POST", BASE + "/admin/realms/dev/partial-export?exportClients=true");
        var token = request("POST", BASE + "/realms/ops/protocol/openid-connect/token");
        for (var request : new ClientRequestContext[]{read, export, token}) {
            filter.filter(request);
            verify(request, never()).abortWith(any());
        }
        assertTrue(plan.isEmpty());
    }

    @Test
    void shouldRejectOtherWritesIncludingTheTokenEndpointInAnotherRealm() {
        var wrongRealm = request("POST", BASE + "/realms/other/protocol/openid-connect/token");
        var unknownEndpoint = request("PUT", BASE + "/admin/server-config");
        var wrongServer = request("POST", "https://other.example.test/auth/admin/realms/dev/clients");
        for (var request : new ClientRequestContext[]{wrongRealm, unknownEndpoint, wrongServer}) {
            assertThrows(IllegalStateException.class, () -> filter.filter(request));
        }
        assertTrue(plan.isEmpty());
    }

    private static ClientRequestContext request(String method, String url) {
        var request = mock(ClientRequestContext.class);
        when(request.getMethod()).thenReturn(method);
        when(request.getUri()).thenReturn(URI.create(url));
        return request;
    }
}
