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
import de.adorsys.keycloak.config.model.RealmImport;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;
import java.util.TreeMap;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.is;

/** The no-delete counterpart of {@link ImportOrganizationsBeyondFirstPageIT}. */
@TestPropertySource(properties = {
        "import.managed.organization=no-delete"
})
class ImportOrganizationsBeyondFirstPageNoDeleteIT extends AbstractImportIT {
    private static final String REALM_NAME = "orgs-beyond-first-page-no-delete";

    ImportOrganizationsBeyondFirstPageNoDeleteIT() {
        this.resourcePath = "import-files/organizations-beyond-first-page";
    }

    @Test
    void shouldKeepOmittedOrganizations() throws Exception {
        importIntoOwnRealm("0_create_12_organizations.json");
        Map<String, String> before = organizationIds();
        assertThat(before, is(aMapWithSize(12)));

        importIntoOwnRealm("2_update_last_and_omit_two_organizations.json");

        assertThat(organizationIds(), is(before));
        assertThat(keycloakProvider.getInstance().realm(REALM_NAME).organizations()
                .get(before.get("org-11")).toRepresentation().getDescription(), is("updated"));
    }

    // The import files are shared with ImportOrganizationsBeyondFirstPageIT, which runs on the same Keycloak
    private void importIntoOwnRealm(String fileName) throws Exception {
        RealmImport realmImport = getFirstImport(fileName);
        realmImport.setRealm(REALM_NAME);
        realmImportService.doImport(realmImport);
    }

    // Reads the organizations directly from Keycloak in one large page, independent of OrganizationRepository
    private Map<String, String> organizationIds() {
        Map<String, String> ids = new TreeMap<>();
        keycloakProvider.getInstance().realm(REALM_NAME).organizations().search(null, null, 0, 1000)
                .forEach(organization -> ids.put(organization.getAlias(), organization.getId()));
        return ids;
    }
}
