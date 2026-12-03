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

import de.adorsys.keycloak.config.model.OrganizationInvitationMemberRepresentation;
import de.adorsys.keycloak.config.model.OrganizationInvitationOrganizationRepresentation;
import de.adorsys.keycloak.config.model.OrganizationInvitationRealmRepresentation;
import de.adorsys.keycloak.config.model.OrganizationInvitationRepresentation;

import java.util.List;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.FormParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Compatibility proxy for the organization invitation APIs introduced by Keycloak 26.5.
 * The project's older supported Admin Client artifacts do not expose the complete API.
 */
public interface OrganizationInvitationResource {

    @GET
    @Path("/admin/realms/{realm}")
    @Produces(MediaType.APPLICATION_JSON)
    OrganizationInvitationRealmRepresentation getRealm(@PathParam("realm") String realm);

    @GET
    @Path("/admin/realms/{realm}/organizations")
    @Produces(MediaType.APPLICATION_JSON)
    List<OrganizationInvitationOrganizationRepresentation> searchOrganizations(
            @PathParam("realm") String realm,
            @QueryParam("search") String search,
            @QueryParam("exact") boolean exact,
            @QueryParam("first") int first,
            @QueryParam("max") int max);

    @GET
    @Path("/admin/realms/{realm}/organizations/{organizationId}/members")
    @Produces(MediaType.APPLICATION_JSON)
    List<OrganizationInvitationMemberRepresentation> searchMembers(
            @PathParam("realm") String realm,
            @PathParam("organizationId") String organizationId,
            @QueryParam("search") String search,
            @QueryParam("exact") boolean exact,
            @QueryParam("first") int first,
            @QueryParam("max") int max);

    @GET
    @Path("/admin/realms/{realm}/organizations/{organizationId}/invitations")
    @Produces(MediaType.APPLICATION_JSON)
    List<OrganizationInvitationRepresentation> searchInvitations(
            @PathParam("realm") String realm,
            @PathParam("organizationId") String organizationId,
            @QueryParam("email") String email,
            @QueryParam("first") int first,
            @QueryParam("max") int max);

    @POST
    @Path("/admin/realms/{realm}/organizations/{organizationId}/members/invite-user")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    Response inviteUser(
            @PathParam("realm") String realm,
            @PathParam("organizationId") String organizationId,
            @FormParam("email") String email,
            @FormParam("firstName") String firstName,
            @FormParam("lastName") String lastName,
            @QueryParam("client_id") String clientId);
}
