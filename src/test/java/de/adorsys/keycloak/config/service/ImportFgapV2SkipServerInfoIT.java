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

package de.adorsys.keycloak.config.service;

import de.adorsys.keycloak.config.AbstractImportIT;
import de.adorsys.keycloak.config.util.VersionUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.keycloak.representations.idm.RealmRepresentation;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.core.Is.is;

/**
 * The dependency pass (authentication flow binding overrides) must not update the system-managed
 * 'admin-permissions' client when server info is skipped (Keycloak 26.8.2 answers 403 to that update).
 */
@TestPropertySource(properties = "keycloak.skip-server-info=true")
@EnabledIf(value = "isKeycloak262orHigher", disabledReason = "FGAP V2 only available in Keycloak 26.2+")
class ImportFgapV2SkipServerInfoIT extends AbstractImportIT {
    private static final String REALM_NAME = "fgap-v2-skip-server-info";

    ImportFgapV2SkipServerInfoIT() {
        this.resourcePath = "import-files/fgap-v2-compatibility";
    }

    static boolean isKeycloak262orHigher() {
        return VersionUtil.ge(KEYCLOAK_VERSION, "26.2");
    }

    @Test
    void shouldImportAdminPermissionsClientWithFlowOverride() throws IOException {
        doImport("12_import_realm_with_admin_permissions_client_flow_override.json");

        RealmRepresentation realm = keycloakProvider.getInstance().realm(REALM_NAME).toRepresentation();
        assertThat(realm.getRealm(), is(REALM_NAME));
    }
}
