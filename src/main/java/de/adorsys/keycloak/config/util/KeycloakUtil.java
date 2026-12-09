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

package de.adorsys.keycloak.config.util;

import org.apache.commons.lang3.StringUtils;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;

import java.util.Map;
import java.util.Objects;

public class KeycloakUtil {
    public static final String REALM_CLIENT_SUFFIX = "-realm";
    private static final String REALM_CLIENT_ATTRIBUTE = "realm_client";
    private static final String MASTER_REALM = "master";

    private KeycloakUtil() {
    }

    private static boolean isDefaultResource(String prefix, String property1, String property2) {
        if (property1 == null || property2 == null) {
            return false;
        }

        return Objects.equals(
                String.format("${%s_%s}", prefix, property1),
                property2
        ) || Objects.equals(
                // offline_access is named '${role_offline-access}' by default
                String.format("${%s_%s}", prefix, property1.replace("_", "-")),
                property2
        );
    }

    public static boolean isDefaultRole(RoleRepresentation role) {
        if (StringUtils.startsWith(role.getName(), "default-roles-") && StringUtils.equals(role.getDescription(), "${role_default-roles}")) {
            return true;
        }

        return isDefaultResource("role", role.getName(), role.getDescription());
    }

    public static boolean isDefaultClient(ClientRepresentation client) {
        return isDefaultResource("client", client.getClientId(), client.getName());
    }

    /**
     * The admin realm is configurable in Keycloak and its name is not exposed by the admin API. Keycloak 26.0+ reports
     * {@code realm_client=true} on the {@code <realm>-realm} clients of the admin realm only, computed from its
     * configuration, so the admin realm is the realm whose own {@code <realm>-realm} client carries it. Older Keycloak
     * versions do not report the attribute; there, only a realm named {@code master} is treated as the admin realm.
     *
     * @param ownRealmClient the client {@code <realmName>-realm} of the realm, or {@code null} if the realm has none
     */
    public static boolean isAdminRealm(String realmName, ClientRepresentation ownRealmClient) {
        if (ownRealmClient == null) {
            return false;
        }

        Map<String, String> attributes = ownRealmClient.getAttributes();
        String realmClient = attributes == null ? null : attributes.get(REALM_CLIENT_ATTRIBUTE);
        if (realmClient == null) {
            return MASTER_REALM.equals(realmName);
        }
        return Boolean.parseBoolean(realmClient);
    }
}
