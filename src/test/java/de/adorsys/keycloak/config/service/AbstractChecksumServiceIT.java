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
import de.adorsys.keycloak.config.model.RealmImport;
import de.adorsys.keycloak.config.properties.ImportConfigProperties;
import de.adorsys.keycloak.config.service.checksum.ChecksumService;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;

import jakarta.ws.rs.NotFoundException;
import java.io.IOException;
import java.text.MessageFormat;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasEntry;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;

abstract class AbstractChecksumServiceIT extends AbstractImportIT {

    private final String realmPrefix = "checksum-" + UUID.randomUUID() + "-";
    private final Set<String> fixtureRealms = new HashSet<>();

    @Autowired
    ChecksumService checksumService;

    AbstractChecksumServiceIT() {
        this.resourcePath = "import-files/simple-realm";
    }

    @AfterEach
    void clearRealms() {
        for (String name : fixtureRealms) {
            try {
                keycloakProvider.getInstance().realm(name).remove();
            } catch (NotFoundException ignored) {
                // Import may have failed before creating this realm.
            }
        }
    }

    private void importFixture(RealmImport realmImport) {
        // Keep the file checksum and source intact, but isolate the target for each test.
        realmImport.setRealm(realmPrefix + realmImport.getRealm());
        fixtureRealms.add(realmImport.getRealm());
        // The normal create path refreshes the admin token before writing the checksum.
        realmImportService.doImport(realmImport);
    }

    private void verifyChecksum(RealmImport realmImport, String expected) {
        var realm = keycloakProvider.getInstance().realm(realmImport.getRealm()).toRepresentation();
        String prefix = MessageFormat.format(ImportConfigProperties.REALM_CHECKSUM_ATTRIBUTE_PREFIX_KEY, "");
        assertThat(realm.getAttributes(), hasEntry(startsWith(prefix), is(expected)));
    }

    void verifyHasToBeUpdated(RealmImport realmImport, boolean expected) {
        assertThat(checksumService.hasToBeUpdated(realmImport), is(expected));
    }

    RealmImport importAndVerifyChecksum(String filename, String checksum) throws IOException {
        var realmImport = getFirstImport(filename);
        importFixture(realmImport);
        verifyChecksum(realmImport, checksum);
        return realmImport;
    }

    RealmImport changedContentsOf(RealmImport original) throws IOException {
        var changed = getFirstImport("01_update_login-theme_to_simple-realm.json");
        changed.setRealm(original.getRealm());
        changed.setSource(original.getSource());
        return changed;
    }

    void verifyMultiDocumentImport() {
        var imports = importFromLocation("classpath:import-files/realm-file-type/auto/2_multi_document.yaml");
        assertThat(imports, hasSize(6));
        for (var realmImport : imports) {
            verifyChecksum(realmImport, "950de6a46f669dbd6c42178fde9d9b6ab3315eed5226c7051ca02c5b35263996");
            verifyHasToBeUpdated(realmImport, false);
        }
    }

    List<RealmImport> importFromLocation(String location) {
        var imports = keycloakImportProvider.readFromLocations(location).getRealmImports().values().stream()
                .flatMap(e -> e.values().stream())
                .flatMap(Collection::stream)
                .toList();
        imports.forEach(this::importFixture);
        return imports;
    }
}
