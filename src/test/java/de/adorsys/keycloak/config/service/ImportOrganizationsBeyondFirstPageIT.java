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
import de.adorsys.keycloak.config.exception.ImportProcessingException;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Keycloak returns only the first 10 organizations without paging parameters. Unlike {@link ImportOrganizationsIT},
 * these tests also run on the builds for Keycloak 26.0 to 26.3, which use OrganizationRepository.java.legacy.
 */
@TestPropertySource(properties = {
        "import.managed.organization=full"
})
class ImportOrganizationsBeyondFirstPageIT extends AbstractImportIT {
    private static final String REALM_NAME = "orgs-beyond-first-page";

    ImportOrganizationsBeyondFirstPageIT() {
        this.resourcePath = "import-files/organizations-beyond-first-page";
    }

    @Test
    @Order(0)
    void shouldNotDeleteOrganizationsWhenTheImportFails() throws Exception {
        doImport("0_create_12_organizations.json");
        Map<String, String> before = organizationIds();
        assertThat(before, is(aMapWithSize(12)));

        // omits org-10 and org-11; Keycloak refuses the last declared organization
        ImportProcessingException error = assertThrows(ImportProcessingException.class,
                () -> doImport("1_try-to_use_domain_of_another_organization.json"));

        assertThat(error.getMessage(), containsString("Cannot create organization 'refused'"));
        assertThat(organizationIds(), is(before));
    }

    @Test
    @Order(1)
    void shouldUpdateTheLastAndDeleteOnlyOmittedOrganizations() throws Exception {
        Map<String, String> expected = organizationIds();
        expected.keySet().removeAll(Set.of("org-03", "org-10"));

        doImport("2_update_last_and_omit_two_organizations.json");

        // unchanged ids: no organization was created again
        assertThat(organizationIds(), is(expected));
        assertThat(keycloakProvider.getInstance().realm(REALM_NAME).organizations()
                .get(expected.get("org-11")).toRepresentation().getDescription(), is("updated"));
    }

    // Reads the organizations directly from Keycloak in one large page, independent of OrganizationRepository
    private Map<String, String> organizationIds() {
        Map<String, String> ids = new TreeMap<>();
        keycloakProvider.getInstance().realm(REALM_NAME).organizations().search(null, null, 0, 1000)
                .forEach(organization -> ids.put(organization.getAlias(), organization.getId()));
        return ids;
    }
}
