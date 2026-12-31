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

package de.adorsys.keycloak.config.service.report;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * One write request to the Keycloak Admin API, translated to the resource it changes.
 *
 * @param type resource type as shown in the report, for example {@code client-role}
 * @param parent distinguishes resources that are only unique below another resource, such as client roles
 * @param id id or name of the resource, or {@code null} if Keycloak assigns it in the response
 */
record AdminWrite(Action action, String type, String parent, String id) {
    enum Action {
        CREATE, UPDATE, DELETE,
        /** Part of a change that another request already counts. It only matters if it fails. */
        PART
    }

    private static final String GROUP = "group";
    private static final String ROLE_COMPOSITE = "role-composite";
    private static final String OTHER = "other";

    /** Resources with their own id: {@code POST <path>} creates one, {@code PUT} and {@code DELETE} use {@code <path>/<id>}. */
    private static final Map<String, String> RESOURCES = Map.ofEntries(
            Map.entry("clients", "client"),
            Map.entry("clients/*/roles", "client-role"),
            Map.entry("clients/*/protocol-mappers/models", "protocol-mapper"),
            Map.entry("clients/*/authz/resource-server/resource", "authorization-resource"),
            Map.entry("clients/*/authz/resource-server/scope", "authorization-scope"),
            Map.entry("clients/*/authz/resource-server/policy", "authorization-policy"),
            Map.entry("client-scopes", "client-scope"),
            Map.entry("client-scopes/*/protocol-mappers/models", "protocol-mapper"),
            Map.entry("roles", "realm-role"),
            Map.entry("groups", GROUP),
            Map.entry("groups/*/children", GROUP),
            Map.entry("users", "user"),
            Map.entry("components", "component"),
            Map.entry("authentication/flows", "authentication-flow"),
            Map.entry("authentication/executions/*/config", "authenticator-config"),
            Map.entry("authentication/config", "authenticator-config"),
            Map.entry("authentication/register-required-action", "required-action"),
            Map.entry("authentication/required-actions", "required-action"),
            Map.entry("identity-provider/instances", "identity-provider"),
            Map.entry("identity-provider/instances/*/mappers", "identity-provider-mapper"),
            Map.entry("organizations", "organization"),
            Map.entry("organizations/*/groups", "organization-group"),
            Map.entry("organizations/*/groups/*/children", "organization-group"),
            Map.entry("workflows", "workflow"));

    /** Assignments and settings below another resource. Any change is one update for the resource that owns them. */
    private static final Map<String, String> SETTINGS = Map.ofEntries(
            Map.entry("clients/*/default-client-scopes", "client-scope-assignment"),
            Map.entry("clients/*/optional-client-scopes", "client-scope-assignment"),
            Map.entry("clients/*/scope-mappings", "scope-mapping"),
            Map.entry("clients/*/roles/*/composites", ROLE_COMPOSITE),
            Map.entry("clients/*/authz/resource-server", "authorization-settings"),
            Map.entry("client-scopes/*/scope-mappings", "scope-mapping"),
            Map.entry("roles/*/composites", ROLE_COMPOSITE),
            Map.entry("roles-by-id/*/composites", ROLE_COMPOSITE),
            Map.entry("groups/*/role-mappings", "group-role-mapping"),
            Map.entry("users/*/role-mappings", "user-role-mapping"),
            Map.entry("users/*/groups", "user-group-membership"),
            Map.entry("users/*/federated-identity", "user-federated-identity"),
            Map.entry("users/profile", "user-profile"),
            Map.entry("default-default-client-scopes", "default-client-scope-assignment"),
            Map.entry("default-optional-client-scopes", "default-client-scope-assignment"),
            Map.entry("default-groups", "default-group-assignment"),
            Map.entry("client-policies/policies", "client-policies"),
            Map.entry("client-policies/profiles", "client-profiles"),
            Map.entry("events/config", "realm-events"),
            Map.entry("localization/*", "message-bundle"),
            Map.entry("user-storage/*/sync", "user-federation-sync"),
            Map.entry("organizations/*/members", "organization-membership"),
            Map.entry("organizations/*/identity-providers", "organization-identity-provider-link"),
            Map.entry("organizations/*/groups/*/members", "organization-group-membership"));

    /**
     * @param path raw path below {@code /admin/realms}, without a leading slash
     */
    static AdminWrite of(String method, String path) {
        List<String> segments = path.isEmpty() ? List.of()
                : Arrays.stream(path.split("/")).map(AdminWrite::decode).toList();
        if (segments.size() <= 1) {
            // Only one realm is imported at a time, so all realm writes are about the same resource
            return new AdminWrite(action(method), "realm", "", "realm");
        }

        List<String> resource = segments.subList(1, segments.size());
        if (isExecution(resource)) {
            // Executions are only written together with their flow
            return new AdminWrite(Action.PART, "authentication-flow", "", null);
        }

        // The longest matching prefix decides, so that clients/<id>/roles is not taken for the client itself
        for (int length = resource.size(); length > 0; length--) {
            List<String> prefix = resource.subList(0, length);
            String settings = find(SETTINGS, prefix);
            if (settings != null) {
                return new AdminWrite(Action.UPDATE, settings, "", String.join("/", prefix));
            }
            String type = find(RESOURCES, prefix);
            if (type != null) {
                return ofResource(method, type, prefix, resource.subList(length, resource.size()));
            }
        }
        return new AdminWrite(action(method), OTHER, "", String.join("/", resource));
    }

    private static AdminWrite ofResource(String method, String type, List<String> collection, List<String> rest) {
        String parent = "client-role".equals(type) ? collection.get(1) : "";
        if (rest.isEmpty()) {
            return new AdminWrite(action(method), type, parent, null);
        }
        // Anything below a resource that is not listed above, such as its permissions or priority, is part of it
        return new AdminWrite(rest.size() > 1 ? Action.UPDATE : action(method), type, parent, rest.get(0));
    }

    private static boolean isExecution(List<String> path) {
        return "authentication".equals(path.get(0))
                && path.contains("executions")
                && !"config".equals(path.get(path.size() - 1));
    }

    AdminWrite withResponse(int status, URI location) {
        // Adding an existing group as a child moves it, which Keycloak answers with 204
        Action actual = action == Action.CREATE && GROUP.equals(type) && status == 204 ? Action.UPDATE : action;
        if (id != null || location == null || location.getRawPath() == null) {
            return new AdminWrite(actual, type, parent, id);
        }
        String path = location.getRawPath();
        return new AdminWrite(actual, type, parent, decode(path.substring(path.lastIndexOf('/') + 1)));
    }

    private static Action action(String method) {
        return switch (method) {
            case "POST" -> Action.CREATE;
            case "DELETE" -> Action.DELETE;
            default -> Action.UPDATE;
        };
    }

    private static String find(Map<String, String> types, List<String> path) {
        return types.entrySet().stream()
                .filter(entry -> matches(entry.getKey().split("/"), path))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);
    }

    private static boolean matches(String[] pattern, List<String> path) {
        if (pattern.length != path.size()) {
            return false;
        }
        for (int index = 0; index < pattern.length; index++) {
            if (!"*".equals(pattern[index]) && !pattern[index].equals(path.get(index))) {
                return false;
            }
        }
        return true;
    }

    private static String decode(String segment) {
        return URLDecoder.decode(segment.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
