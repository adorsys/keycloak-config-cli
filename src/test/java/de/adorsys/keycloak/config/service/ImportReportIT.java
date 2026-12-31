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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.adorsys.keycloak.config.AbstractImportIT;
import de.adorsys.keycloak.config.KeycloakConfigApplication;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.RealmRepresentation;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/** Runs the CLI with {@code --import.report.file} and compares the report with Keycloak. */
class ImportReportIT extends AbstractImportIT {
    private static final String FILES = "src/test/resources/import-files/import-report/";

    @TempDir
    Path directory;

    @Test
    @Order(0)
    void shouldReportAppliedChanges() throws IOException {
        JsonNode report = runImport(0, "1_first.json");

        assertThat(report.path("result").asText(), is("success"));
        assertThat(report.path("realms").size(), is(1));
        assertThat(report.at("/realms/0/realm").asText(), is("import-report-first"));
        assertThat(report.at("/realms/0/result").asText(), is("changed"));
        for (String type : List.of("realm", "client", "realm-role", "group")) {
            assertThat(type, report.at("/realms/0/resources/" + type + "/created").asInt(), is(1));
        }
        assertThat(report.at("/summary/failed").asInt(), is(0));

        RealmResource realm = keycloakProvider.getInstance().realm("import-report-first");
        assertThat(realm.clients().findByClientId("report-client"), hasSize(1));
        assertThat(realm.roles().get("report-role").toRepresentation().getDescription(), is("Reported role"));
        assertThat(realm.groups().groups(), hasSize(1));
    }

    @Test
    @Order(1)
    void shouldTellACacheSkipFromAnUnchangedImport() throws IOException {
        JsonNode skipped = runImport(0, "1_first.json").at("/realms/0");
        assertThat(skipped.path("result").asText(), is("skipped"));
        assertThat(skipped.path("skipReason").asText(), is("checksum-unchanged"));

        JsonNode unchanged = runImport(0, "1_first.json", "--import.cache.enabled=false").at("/realms/0");
        assertThat(unchanged.path("result").asText(), is("unchanged"));
        assertThat(unchanged.path("resources").size(), is(0));
    }

    @Test
    @Order(2)
    void shouldKeepAppliedChangesOfAFailedImport() throws IOException {
        JsonNode report = runImport(1, "*.json");

        assertThat(report.path("result").asText(), is("failed"));
        assertThat(report.at("/realms/0/result").asText(), is("skipped"));

        JsonNode failed = report.at("/realms/1");
        assertThat(failed.path("realm").asText(), is("import-report-failing"));
        assertThat(failed.path("result").asText(), is("failed"));
        assertThat(failed.path("failedStage").asText(), is("components"));
        assertThat(failed.at("/resources/client/created").asInt(), is(1));
        assertThat(failed.at("/resources/component/failed").asInt(), is(1));
        assertThat(failed.at("/resources/component/created").asInt(), is(0));

        assertThat(report.at("/realms/2/result").asText(), is("not-started"));

        List<String> realms = keycloakProvider.getInstance().realms().findAll().stream()
                .map(RealmRepresentation::getRealm).toList();
        assertThat(realms, hasItems("import-report-first", "import-report-failing"));
        assertThat(realms, not(hasItem("import-report-not-reached")));
        assertThat(keycloakProvider.getInstance().realm("import-report-failing").clients()
                .findByClientId("applied-client"), hasSize(1));
    }

    private JsonNode runImport(int exitCode, String files, String... arguments) throws IOException {
        Path file = directory.resolve("report.json");
        String[] allArguments = new String[arguments.length + 3];
        allArguments[0] = "--import.files.locations=" + FILES + files;
        allArguments[1] = "--import.report.file=" + file;
        // With debug logging, the runner also throws the import error
        allArguments[2] = "--logging.level.de.adorsys.keycloak.config.KeycloakConfigRunner=error";
        System.arraycopy(arguments, 0, allArguments, 3, arguments.length);

        Runtime runtime = spy(Runtime.getRuntime());
        try (MockedStatic<Runtime> runtimeUtil = mockStatic(Runtime.class)) {
            runtimeUtil.when(Runtime::getRuntime).thenReturn(runtime);
            doNothing().when(runtime).exit(anyInt());

            KeycloakConfigApplication.main(allArguments);

            verify(runtime).exit(exitCode);
        }

        String report = Files.readString(file);
        for (String secret : List.of("report-client-secret", "applied-client-secret", "Bearer", "does-not-exist",
                System.getProperty("keycloak.password"))) {
            assertThat(report, not(containsString(secret)));
        }
        return new ObjectMapper().readTree(report);
    }
}
