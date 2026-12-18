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

package de.adorsys.keycloak.config.service;

import de.adorsys.keycloak.config.AbstractImportIT;
import de.adorsys.keycloak.config.service.dryrun.DryRunPlan;
import de.adorsys.keycloak.config.util.CloneUtil;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

@TestPropertySource(properties = {
        "import.dry-run=true",
        "import.remote-state.enabled=false"
})
class ImportDryRunIT extends AbstractImportIT {
    private static final String REALM_NAME = "dry-run";

    @Autowired
    public DryRunPlan dryRunPlan;

    ImportDryRunIT() {
        this.resourcePath = "import-files/dry-run";
    }

    @Test
    @Order(0)
    void shouldCreateRealmViaAdminClient() throws IOException {
        RealmRepresentation realm = CloneUtil.deepClone(getFirstImport("0_create_realm.json"), RealmRepresentation.class);

        try (Keycloak adminClient = plainAdminClient()) {
            adminClient.realms().create(realm);
            assertThat(adminClient.realm(REALM_NAME).toRepresentation().getRealm(), is(REALM_NAME));
        }
    }

    @Test
    @Order(1)
    void shouldPlanChangesWithoutApplyingThem() throws IOException {
        dryRunPlan.clear();
        doImport("1_update_realm.json");

        List<DryRunPlan.PlannedChange> changes = dryRunPlan.getChanges();
        assertThat(changes, is(not(empty())));

        boolean plansRealmUpdate = changes.stream().anyMatch(
                change -> change.getType() == DryRunPlan.ChangeType.UPDATE && "realm".equals(change.getResource()));
        assertThat("expected a planned realm update in: " + changes, plansRealmUpdate, is(true));

        boolean plansClientCreate = changes.stream().anyMatch(
                change -> change.getType() == DryRunPlan.ChangeType.CREATE && "clients".equals(change.getResource()));
        assertThat("expected a planned client creation in: " + changes, plansClientCreate, is(true));
        assertThat(dryRunPlan.isIncomplete(), is(false));

        try (Keycloak adminClient = plainAdminClient()) {
            RealmRepresentation realm = adminClient.realm(REALM_NAME).toRepresentation();
            assertThat(realm.getLoginTheme(), is(nullValue()));

            assertThat(adminClient.realm(REALM_NAME).clients().findByClientId("dry-run-client"), is(empty()));

            boolean roleExists = adminClient.realm(REALM_NAME).roles().list().stream()
                    .anyMatch(role -> "dry-run-role".equals(role.getName()));
            assertThat(roleExists, is(false));
        }
    }

    @Test
    @Order(2)
    void shouldDetectNoChangesForIdenticalImport() throws IOException {
        dryRunPlan.clear();
        doImport("2_no_change.json");

        assertThat(dryRunPlan.getChanges(), is(empty()));
    }

    @Test
    @Order(3)
    void shouldPlanFullCreationOfNewRealm() throws IOException {
        dryRunPlan.clear();
        doImport("3_create_new_realm.json");

        List<DryRunPlan.PlannedChange> changes = dryRunPlan.getChanges();
        assertThat(changes, hasSize(1));
        assertThat(changes.get(0).getType(), is(DryRunPlan.ChangeType.CREATE));
        assertThat(changes.get(0).getRealm(), is("dry-run-new"));

        try (Keycloak adminClient = plainAdminClient()) {
            boolean realmExists = adminClient.realms().findAll().stream()
                    .anyMatch(realm -> "dry-run-new".equals(realm.getRealm()));
            assertThat(realmExists, is(false));
        }
    }

    @Test
    @Order(4)
    void shouldPlanAnOmittedClientDeletionWithoutDeletingIt() throws IOException {
        var obsolete = new ClientRepresentation();
        obsolete.setClientId("dry-run-obsolete");
        obsolete.setProtocol("openid-connect");
        try (Keycloak adminClient = plainAdminClient()) {
            var clients = adminClient.realm(REALM_NAME).clients();
            try (var response = clients.create(obsolete)) {
                assertThat(response.getStatus(), is(201));
            }

            dryRunPlan.clear();
            doImport("1_update_realm.json");

            boolean plansDeletion = dryRunPlan.getChanges().stream()
                    .anyMatch(change -> change.getType() == DryRunPlan.ChangeType.DELETE
                            && change.getResource().startsWith("clients/"));
            assertThat(plansDeletion, is(true));
            assertThat(clients.findByClientId(obsolete.getClientId()), hasSize(1));
        }
    }

    private static Keycloak plainAdminClient() {
        return Keycloak.getInstance(
                System.getProperty("keycloak.url"),
                "master",
                System.getProperty("keycloak.user"),
                System.getProperty("keycloak.password"),
                "admin-cli");
    }
}
