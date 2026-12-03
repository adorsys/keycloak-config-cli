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

package de.adorsys.keycloak.config.resource;

import de.adorsys.keycloak.config.model.OrganizationIdentityProviderLinkRepresentation;
import de.adorsys.keycloak.config.model.OrganizationIdentityProviderRepresentation;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * JAX-RS proxy for Keycloak 26.8+ per-organization identity-provider link settings.
 * The separately versioned Admin Client exposes this endpoint only in newer 26.0.x releases.
 */
public interface OrganizationIdentityProviderLinkResource {

    @GET
    @Path("/admin/realms/{realm}/organizations/{organizationId}/identity-providers/{alias}")
    @Produces(MediaType.APPLICATION_JSON)
    OrganizationIdentityProviderRepresentation getIdentityProvider(
            @PathParam("realm") String realm,
            @PathParam("organizationId") String organizationId,
            @PathParam("alias") String alias);

    @PUT
    @Path("/admin/realms/{realm}/organizations/{organizationId}/identity-providers/{alias}")
    @Consumes(MediaType.APPLICATION_JSON)
    Response updateIdentityProviderLink(
            @PathParam("realm") String realm,
            @PathParam("organizationId") String organizationId,
            @PathParam("alias") String alias,
            OrganizationIdentityProviderLinkRepresentation link);
}
