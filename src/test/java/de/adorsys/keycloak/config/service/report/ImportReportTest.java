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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.adorsys.keycloak.config.exception.InvalidImportException;
import de.adorsys.keycloak.config.model.RealmImport;
import de.adorsys.keycloak.config.properties.ImportConfigProperties;
import de.adorsys.keycloak.config.properties.ImportConfigProperties.ImportReportProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.ws.rs.client.ClientRequestContext;
import jakarta.ws.rs.client.ClientResponseContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Sends requests through {@link ImportReportFilter} and reads the resulting report. */
class ImportReportTest {
    private static final String SERVER = "https://keycloak.example.test/auth/";
    private static final String ADMIN = SERVER + "admin/realms";
    private static final String REALM = ADMIN + "/demo";

    @TempDir
    Path directory;

    private Path file;
    private ImportReport report;
    private ImportReportFilter filter;

    @BeforeEach
    void setup() {
        file = directory.resolve("reports/import.json");
        report = new ImportReport(properties(file.toString(), false));
        filter = new ImportReportFilter(SERVER, report);
    }

    @ParameterizedTest
    @CsvSource({
            "POST,   '',                                                            realm,                                created",
            "PUT,    /demo,                                                         realm,                                updated",
            "POST,   /demo/clients,                                                 client,                               created",
            "DELETE, /demo/clients/1,                                               client,                               deleted",
            "PUT,    /demo/clients/1/management/permissions,                        client,                               updated",
            "POST,   /demo/clients/1/roles,                                         client-role,                          created",
            "DELETE, /demo/clients/1/roles/admin,                                   client-role,                          deleted",
            "POST,   /demo/clients/1/roles/admin/composites,                        role-composite,                       updated",
            "DELETE, /demo/clients/1/default-client-scopes/2,                       client-scope-assignment,              updated",
            "POST,   /demo/clients/1/protocol-mappers/models,                       protocol-mapper,                      created",
            "PUT,    /demo/clients/1/authz/resource-server,                         authorization-settings,               updated",
            "DELETE, /demo/clients/1/authz/resource-server/policy/2,                authorization-policy,                 deleted",
            "POST,   /demo/roles,                                                   realm-role,                           created",
            "DELETE, /demo/roles/a/composites,                                      role-composite,                       updated",
            "POST,   /demo/groups/1/children,                                       group,                                created",
            "POST,   /demo/groups/1/role-mappings/realm,                            group-role-mapping,                   updated",
            "PUT,    /demo/users/1,                                                 user,                                 updated",
            "PUT,    /demo/users/1/groups/2,                                        user-group-membership,                updated",
            "PUT,    /demo/users/profile,                                           user-profile,                         updated",
            "DELETE, /demo/authentication/flows/1,                                  authentication-flow,                  deleted",
            "POST,   /demo/authentication/executions/1/config,                      authenticator-config,                 created",
            "DELETE, /demo/authentication/config/1,                                 authenticator-config,                 deleted",
            "POST,   /demo/authentication/register-required-action,                 required-action,                      created",
            "POST,   /demo/authentication/required-actions/a/raise-priority,        required-action,                      updated",
            "DELETE, /demo/identity-provider/instances/github/mappers/1,            identity-provider-mapper,             deleted",
            "POST,   /demo/localization/nl,                                         message-bundle,                       updated",
            "POST,   /demo/organizations/1/members,                                 organization-membership,              updated",
            "DELETE, /demo/organizations/1/groups/2,                                organization-group,                   deleted",
            "PUT,    /demo/organizations/1/groups/2/members/3,                      organization-group-membership,        updated",
            "POST,   /demo/something-new,                                           other,                                created"
    })
    void shouldNameTheResourceAndTheChange(String method, String path, String type, String outcome) throws IOException {
        start(realm("demo"));

        send(method, ADMIN + path, 200);

        JsonNode resources = finish(false).at("/realms/0/resources");
        assertEquals(1, resources.size(), resources::toString);
        assertEquals(1, resources.path(type).path(outcome).asInt(), resources::toString);
    }

    @Test
    void shouldCountAResourceOnceByItsFinalChange() throws IOException {
        start(realm("demo"));

        create("/clients", "/clients/new");
        send("PUT", REALM + "/clients/new", 204);
        send("PUT", REALM + "/clients/old", 204);
        send("PUT", REALM + "/clients/old", 204);
        create("/authentication/flows", "/authentication/flows/temporary");
        send("DELETE", REALM + "/authentication/flows/temporary", 204);
        send("DELETE", REALM + "/roles/a%20b", 204);
        create("/roles", "/roles/a%20b");
        // roles with the same name of two clients
        create("/clients/1/roles", "/clients/1/roles/admin");
        create("/clients/2/roles", "/clients/2/roles/admin");

        JsonNode document = finish(false);
        JsonNode resources = document.at("/realms/0/resources");
        assertEquals("changed", document.at("/realms/0/result").asText());
        assertEquals(counts(1, 1, 0, 0), resources.path("client"));
        assertEquals(counts(0, 1, 0, 0), resources.path("realm-role"));
        assertEquals(counts(2, 0, 0, 0), resources.path("client-role"));
        assertFalse(resources.has("authentication-flow"));
        assertEquals(counts(3, 2, 0, 0), document.path("summary"));
    }

    @Test
    void shouldNotCountReadsAndBookkeeping() throws IOException {
        start(realm("demo"));

        send("GET", REALM + "/clients", 200);
        send("POST", REALM + "/partial-export", 200);
        send("POST", SERVER + "realms/master/protocol/openid-connect/token", 200);
        report.ignoreChanges(() -> send("PUT", REALM, 204));
        send("PUT", REALM + "/authentication/flows/browser/executions", 202);

        JsonNode document = finish(false);
        assertEquals("success", document.path("result").asText());
        assertEquals("unchanged", document.at("/realms/0/result").asText());
        assertTrue(document.at("/realms/0/resources").isEmpty());
    }

    @Test
    void shouldKeepAppliedChangesAndNameTheStageOfAFailedImport() throws IOException {
        RealmImport skipped = realm("skipped");
        RealmImport failing = realm("failing");
        report.prepare();
        report.setRealms(List.of(skipped, failing, realm("next")));
        report.startRealm(skipped);
        report.skipRealm();
        report.finishRealm();
        report.startRealm(failing);
        report.startStage("clients");
        create("/clients", "/clients/1");
        // The stage succeeds, so the import accepted that this membership already exists
        send("POST", REALM + "/organizations/1/members", 409);
        report.startStage("groups");
        send("POST", REALM + "/groups", 400);
        // The connection broke before an answer arrived
        filter.filter(request("PUT", REALM + "/groups/1"));

        assertTrue(report.write(true));

        JsonNode document = read();
        assertEquals("failed", document.path("result").asText());
        assertEquals("skipped", document.at("/realms/0/result").asText());
        assertEquals("checksum-unchanged", document.at("/realms/0/skipReason").asText());
        assertEquals("failed", document.at("/realms/1/result").asText());
        assertEquals("groups", document.at("/realms/1/failedStage").asText());
        assertEquals(counts(1, 0, 0, 0), document.at("/realms/1/resources/client"));
        assertEquals(counts(0, 0, 0, 2), document.at("/realms/1/resources/group"));
        assertEquals(2, document.at("/realms/1/resources").size());
        assertEquals("not-started", document.at("/realms/2/result").asText());
        assertTrue(document.at("/realms/2/failedStage").isMissingNode());
        assertEquals(counts(1, 0, 0, 2), document.path("summary"));
    }

    @Test
    void shouldReportAFailureBeforeTheFirstRealm() throws IOException {
        report.prepare();

        assertTrue(report.write(true));

        assertEquals("failed", read().path("result").asText());
        assertTrue(read().path("realms").isEmpty());
    }

    @Test
    void shouldRemoveCredentialsFromTheSource() throws IOException {
        RealmImport realm = realm("demo");
        realm.setSource("https://user:p@ssword@config.example.test/realm.json?token=secret#secret");
        start(realm);

        assertEquals("https://config.example.test/realm.json", finish(false).at("/realms/0/source").asText());
    }

    @Test
    void shouldRemoveTheReportOfAnEarlierRunBeforeTheImport() throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, "old");

        report.prepare();

        assertFalse(Files.exists(file));
    }

    @Test
    void shouldFailBeforeTheImportWhenNoReportCanBeWritten() throws IOException {
        Path notADirectory = Files.writeString(directory.resolve("file"), "");
        var unwritable = new ImportReport(properties(notADirectory.resolve("import.json").toString(), false));
        var directoryReport = new ImportReport(properties(directory.toString(), false));
        var dryRun = new ImportReport(properties(file.toString(), true));

        for (ImportReport invalid : List.of(unwritable, directoryReport, dryRun)) {
            assertThrows(InvalidImportException.class, invalid::prepare);
            // Nothing to write: the import did not start
            assertTrue(invalid.write(true));
        }
        assertFalse(Files.exists(file));
    }

    @Test
    void shouldTellWhenTheReportCannotBeWrittenAfterTheImport() throws IOException {
        start(realm("demo"));
        report.finishRealm();
        Files.delete(file.getParent());

        assertFalse(report.write(false));
    }

    @Test
    void shouldDoNothingWithoutAFile() throws IOException {
        for (String unset : new String[]{null, "", " "}) {
            var disabled = new ImportReport(properties(unset, true));
            RealmImport realm = realm("demo");

            assertFalse(disabled.isEnabled());
            disabled.prepare();
            disabled.setRealms(List.of(realm));
            disabled.startRealm(realm);
            disabled.startStage("clients");
            disabled.finishRealm();
            assertTrue(disabled.write(false));
        }
        try (var files = Files.list(directory)) {
            assertEquals(0, files.count());
        }
    }

    private void start(RealmImport realm) {
        report.prepare();
        report.setRealms(List.of(realm));
        report.startRealm(realm);
    }

    private JsonNode finish(boolean failed) throws IOException {
        report.finishRealm();
        assertTrue(report.write(failed));
        return read();
    }

    private JsonNode read() throws IOException {
        return new ObjectMapper().readTree(file.toFile());
    }

    private void create(String path, String location) {
        answer(request("POST", REALM + path), 201, URI.create(REALM + location));
    }

    private void send(String method, String url, int status) {
        answer(request(method, url), status, null);
    }

    private void answer(ClientRequestContext request, int status, URI location) {
        var response = mock(ClientResponseContext.class);
        when(response.getStatus()).thenReturn(status);
        when(response.getLocation()).thenReturn(location);
        filter.filter(request);
        filter.filter(request, response);
    }

    private static ClientRequestContext request(String method, String url) {
        Map<String, Object> requestProperties = new HashMap<>();
        var request = mock(ClientRequestContext.class);
        when(request.getMethod()).thenReturn(method);
        when(request.getUri()).thenReturn(URI.create(url));
        doAnswer(call -> requestProperties.put(call.getArgument(0), call.getArgument(1)))
                .when(request).setProperty(anyString(), any());
        when(request.getProperty(anyString())).thenAnswer(call -> requestProperties.get(call.<String>getArgument(0)));
        return request;
    }

    private static JsonNode counts(int created, int updated, int deleted, int failed) {
        return new ObjectMapper().createObjectNode()
                .put("created", created).put("updated", updated).put("deleted", deleted).put("failed", failed);
    }

    private static RealmImport realm(String name) {
        RealmImport realmImport = new RealmImport();
        realmImport.setRealm(name);
        realmImport.setSource("file:/config/" + name + ".json");
        return realmImport;
    }

    private static ImportConfigProperties properties(String file, boolean dryRun) {
        ImportConfigProperties properties = mock(ImportConfigProperties.class);
        when(properties.getReport()).thenReturn(new ImportReportProperties(file));
        when(properties.isDryRun()).thenReturn(dryRun);
        return properties;
    }
}
