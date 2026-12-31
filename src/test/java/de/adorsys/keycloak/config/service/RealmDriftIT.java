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
import de.adorsys.keycloak.config.KeycloakConfigApplication;
import de.adorsys.keycloak.config.KeycloakConfigRunner;
import de.adorsys.keycloak.config.service.dryrun.DryRunPlan;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.RealmRepresentation;
import org.springframework.boot.SpringApplication;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Someone changes a realm in Keycloak between two imports of the same file. Documented in docs/CONFIGURATION.md.
 */
class RealmDriftIT extends AbstractImportIT {
    private static final String REALM_NAME = "realm-drift";
    private static final String CACHE_KEY = "realm-drift";
    private static final String CHECKSUM_ATTRIBUTE = "de.adorsys.keycloak.config.import-checksum-" + CACHE_KEY;

    @TempDir
    Path directory;

    private Path file;
    private String checksum;

    @BeforeEach
    void importRealmAndEditItInKeycloak() throws IOException {
        file = directory.resolve("realm.json");
        writeDisplayName("From file");
        runImport();
        assertThat(displayName(), is("From file"));

        RealmRepresentation realm = realm().toRepresentation();
        realm.setDisplayName("Manual edit");
        realm().update(realm);
        assertThat(displayName(), is("Manual edit"));

        checksum = checksum();
        assertThat(checksum, is(notNullValue()));
    }

    @AfterEach
    void removeRealm() {
        realm().remove();
    }

    @Test
    void shouldKeepTheEditWhenTheFileIsUnchanged() {
        runImport();

        assertThat(displayName(), is("Manual edit"));
        assertThat(checksum(), is(checksum));
    }

    @Test
    void shouldReportTheEditInADryRunWithoutChangingTheRealm() {
        List<DryRunPlan.PlannedChange> changes = runImport("--import.dry-run=true");

        assertThat(changes, hasSize(1));
        assertThat(changes.get(0).getType(), is(DryRunPlan.ChangeType.UPDATE));
        assertThat(changes.get(0).getRealm(), is(REALM_NAME));
        assertThat(changes.get(0).getResource(), is("realm"));
        assertThat(displayName(), is("Manual edit"));
        assertThat(checksum(), is(checksum));
    }

    @Test
    void shouldRestoreTheFileWithoutTheCache() {
        runImport("--import.cache.enabled=false");

        assertThat(displayName(), is("From file"));
    }

    @Test
    void shouldApplyAChangedFileWithTheCache() throws IOException {
        writeDisplayName("New name");

        runImport();

        assertThat(displayName(), is("New name"));
        assertThat(checksum(), is(not(checksum)));
    }

    private void writeDisplayName(String displayName) throws IOException {
        Files.writeString(file, """
                {
                  "enabled": true,
                  "realm": "%s",
                  "displayName": "%s"
                }
                """.formatted(REALM_NAME, displayName));
    }

    /** Starts the CLI from scratch, as a new deployment does. */
    private List<DryRunPlan.PlannedChange> runImport(String... options) {
        List<String> arguments = new ArrayList<>(List.of(
                "--import.files.locations=" + file,
                "--import.cache.key=" + CACHE_KEY));
        arguments.addAll(Arrays.asList(options));

        try (var context = SpringApplication.run(KeycloakConfigApplication.class, arguments.toArray(new String[0]))) {
            assertThat(context.getBean(KeycloakConfigRunner.class).getExitCode(), is(0));
            return context.getBean(DryRunPlan.class).getChanges();
        }
    }

    private RealmResource realm() {
        return keycloakProvider.getInstance().realm(REALM_NAME);
    }

    private String displayName() {
        return realm().toRepresentation().getDisplayName();
    }

    private String checksum() {
        return realm().toRepresentation().getAttributes().get(CHECKSUM_ATTRIBUTE);
    }
}
