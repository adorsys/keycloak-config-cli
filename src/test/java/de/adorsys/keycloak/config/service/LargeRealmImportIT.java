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

package de.adorsys.keycloak.config.service;

import de.adorsys.keycloak.config.AbstractImportIT;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.resource.RealmResource;

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/** Checks an import that needs several pages of clients and groups. {@link LargeRealmImportBenchmark} measures larger ones. */
@Timeout(value = 300, unit = TimeUnit.SECONDS)
class LargeRealmImportIT extends AbstractImportIT {
    private static final String REALM_NAME = "large-realm";

    @TempDir
    Path directory;

    @AfterEach
    void removeRealm() {
        realm().remove();
    }

    @Test
    void shouldImportResourcesOfEveryPage() throws Exception {
        LargeRealm largeRealm = new LargeRealm(REALM_NAME, 2 * LargeRealm.PAGE_SIZE + 10);

        LargeRealm.runImport(largeRealm.write(directory, false), false);
        largeRealm.verify(realm(), false);

        LargeRealm.runImport(largeRealm.write(directory, true), false);
        largeRealm.verify(realm(), true);
    }

    private RealmResource realm() {
        return keycloakProvider.getInstance().realm(REALM_NAME);
    }
}
