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


package de.adorsys.keycloak.config.resource;

import org.keycloak.representations.idm.IdentityProviderRepresentation;

import java.util.List;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

/**
 * JAX-RS proxy interface for one page of the identity providers of a realm. Recent Keycloak versions return at most
 * 100 identity providers when no {@code max} is given. The admin client's paged {@code find} method does not exist
 * in every supported admin client version, so this interface is used instead.
 */
public interface IdentityProviderInstancesResource {

    @GET
    @Path("/admin/realms/{realm}/identity-provider/instances")
    @Produces(MediaType.APPLICATION_JSON)
    List<IdentityProviderRepresentation> getPage(
            @PathParam("realm") String realm,
            @QueryParam("first") Integer first,
            @QueryParam("max") Integer max
    );
}
