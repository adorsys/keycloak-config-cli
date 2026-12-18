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

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import jakarta.ws.rs.client.ClientRequestContext;
import jakarta.ws.rs.client.ClientRequestFilter;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriBuilder;

/**
 * Blocks every write request against the Keycloak Admin API while running in dry-run mode
 * ({@code import.dry-run=true}) and records it as a {@link DryRunPlan.PlannedChange} instead.
 *
 * <p>Read requests (GET/HEAD/OPTIONS) and the login realm's token and logout requests pass through.
 * All other requests are blocked, including writes to unknown endpoints. Blocked creates answer with a synthetic
 * {@code 201 Created} and a {@code dry-run-*} id, blocked updates and deletes with
 * {@code 204 No Content}.
 */
public final class DryRunClientRequestFilter implements ClientRequestFilter {
    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final List<String> DETAIL_PROPERTIES = List.of("clientId", "username", "alias", "name", "id");
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .setSerializationInclusion(JsonInclude.Include.NON_NULL);

    private final DryRunPlan plan;
    private final URI server;
    private final String adminPath;
    private final String tokenPath;
    private final String logoutPath;
    private final AtomicLong idCounter = new AtomicLong();

    public DryRunClientRequestFilter(String serverUrl, String loginRealm, DryRunPlan plan) {
        this.plan = Objects.requireNonNull(plan);
        this.server = URI.create(serverUrl);
        this.adminPath = server.getRawPath().replaceAll("/+$", "") + "/admin/realms";
        var oidc = UriBuilder.fromUri(server).path("realms").segment(loginRealm).path("protocol/openid-connect");
        this.tokenPath = oidc.clone().path("token").build().getRawPath();
        this.logoutPath = oidc.path("logout").build().getRawPath();
    }

    @Override
    public void filter(ClientRequestContext requestContext) {
        String method = requestContext.getMethod();
        if (READ_METHODS.contains(method)) {
            return;
        }

        URI request = requestContext.getUri();
        String path = request.getRawPath();
        boolean sameServer = server.getScheme().equalsIgnoreCase(request.getScheme())
                && server.getRawAuthority().equalsIgnoreCase(request.getRawAuthority());
        if (sameServer && "POST".equals(method) && (tokenPath.equals(path) || logoutPath.equals(path))) {
            return;
        }
        if (!sameServer || !(path.equals(adminPath) || path.startsWith(adminPath + "/"))) {
            throw new IllegalStateException("Dry-run blocked a write outside the Keycloak realm API");
        }

        String remainder = path.substring(adminPath.length());
        String realm = null;
        String resource = "realm";
        if (remainder.length() > 1) {
            String[] parts = remainder.substring(1).split("/", 2);
            realm = URLDecoder.decode(parts[0].replace("+", "%2B"), StandardCharsets.UTF_8);
            if (parts.length > 1) {
                resource = parts[1];
            }
        }

        if ("POST".equals(method) && "partial-export".equals(resource)) {
            return;
        }

        DryRunPlan.ChangeType changeType = toChangeType(method);
        JsonNode entity = toJson(requestContext.getEntity());
        String detail = extractDetail(entity);
        if (realm == null && changeType == DryRunPlan.ChangeType.CREATE && entity != null) {
            realm = entity.path("realm").asText(null);
        }
        plan.record(changeType, realm, resource, detail);

        requestContext.abortWith(buildResponse(method, request));
    }

    private DryRunPlan.ChangeType toChangeType(String method) {
        return switch (method) {
            case "POST" -> DryRunPlan.ChangeType.CREATE;
            case "DELETE" -> DryRunPlan.ChangeType.DELETE;
            default -> DryRunPlan.ChangeType.UPDATE;
        };
    }

    private Response buildResponse(String method, URI requestUri) {
        if (!"POST".equals(method)) {
            return Response.noContent().build();
        }

        URI location = UriBuilder.fromUri(requestUri)
                .replaceQuery(null)
                .path("dry-run-" + idCounter.incrementAndGet())
                .build();
        return Response.created(location).build();
    }

    private JsonNode toJson(Object entity) {
        try {
            return OBJECT_MAPPER.valueToTree(entity);
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    private String extractDetail(JsonNode entity) {
        if (entity != null && entity.isObject()) {
            for (String property : DETAIL_PROPERTIES) {
                JsonNode value = entity.get(property);
                if (value != null && value.isTextual()) {
                    return property + "=" + value.asText();
                }
            }
        }

        return null;
    }
}
