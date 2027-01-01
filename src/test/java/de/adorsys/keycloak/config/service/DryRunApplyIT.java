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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.is;

/**
 * Compares the plan of a dry run with what the same import changes afterwards. Every run starts the packaged JAR in its
 * own process, with the checksum cache disabled. Documented in docs/DRY_RUN.md.
 */
@Timeout(value = 300, unit = TimeUnit.SECONDS)
class DryRunApplyIT extends AbstractImportIT {
    private static final String REALM_NAME = "dry-run-apply";
    private static final Pattern PLANNED_CHANGE = Pattern.compile("realm '" + REALM_NAME + "': [+~-] (.+)$", Pattern.MULTILINE);
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final String INITIAL = """
            {"enabled": true, "realm": "%s", "displayName": "Before", "groups": [{"name": "managed-group"}]}
            """.formatted(REALM_NAME);
    private static final String CHANGED = """
            {
              "enabled": true,
              "realm": "%s",
              "displayName": "After",
              "clients": [{"clientId": "new-client", "publicClient": true, "redirectUris": ["https://app.example.com/*"]}],
              "groups": []
            }
            """.formatted(REALM_NAME);

    @TempDir
    Path directory;

    private String managedGroupId;
    private String manualGroupId;
    private Snapshot before;

    @BeforeEach
    void importManagedGroupAndCreateAnotherOneByHand() throws Exception {
        CliRun setup = runCli(write("initial.json", INITIAL));
        assertThat(setup.output(), setup.exitCode(), is(0));

        GroupRepresentation manual = new GroupRepresentation();
        manual.setName("manual-group");
        realm().groups().add(manual).close();

        managedGroupId = groupId("managed-group");
        manualGroupId = groupId("manual-group");
        before = Snapshot.of(realm());
    }

    @AfterEach
    void removeRealm() {
        realm().remove();
    }

    @Test
    void shouldApplyExactlyWhatWasPlanned() throws Exception {
        CliRun emptyPlan = runCli(write("initial.json", INITIAL), "--dry-run");
        assertThat(emptyPlan.output(), emptyPlan.exitCode(), is(0));
        assertThat(emptyPlan.plannedChanges(), is(empty()));
        assertRealmUnchanged("empty plan");

        Path changed = write("changed.json", CHANGED);
        CliRun plan = runCli(changed, "--dry-run");
        assertThat(plan.output(), plan.exitCode(), is(0));
        assertThat(plan.plannedChanges(), containsInAnyOrder(
                "UPDATE realm",
                "CREATE clients (clientId=new-client)",
                "DELETE groups/" + managedGroupId));
        assertRealmUnchanged("complete plan");

        CliRun applied = runCli(changed);
        assertThat(applied.output(), applied.exitCode(), is(0));
        Snapshot after = Snapshot.of(realm());

        // the attributes hold the checksum and the remote state, which the plan does not mention
        assertThat("changed realm fields", changedKeys(before.realm(), after.realm()),
                containsInAnyOrder("displayName", "attributes"));
        assertThat(realm().toRepresentation().getDisplayName(), is("After"));
        String newClientId = realm().clients().findByClientId("new-client").get(0).getId();
        assertThat("changed clients", changedKeys(before.clients(), after.clients()), is(Set.of(newClientId)));
        assertThat("changed groups", changedKeys(before.groups(), after.groups()), is(Set.of(managedGroupId)));
        assertThat("remaining groups", after.groups().keySet(), is(Set.of(manualGroupId)));
        assertThat("changed roles", changedKeys(before.roles(), after.roles()), is(empty()));

        CliRun secondPlan = runCli(changed, "--dry-run");
        assertThat(secondPlan.output(), secondPlan.exitCode(), is(0));
        assertThat(secondPlan.plannedChanges(), is(empty()));
    }

    @Test
    void shouldReturnOneForAnUnreadableFile() throws Exception {
        CliRun run = runCli(directory.resolve("missing.json"), "--dry-run");

        assertThat(run.output(), run.exitCode(), is(1));
        assertThat(run.output(), containsString("missing.json"));
        assertRealmUnchanged("unreadable file");
    }

    @Test
    void shouldReturnTwoWhenAChangeNeedsAPlannedResource() throws Exception {
        CliRun run = runCli(write("client-role.json", """
                {
                  "enabled": true,
                  "realm": "%s",
                  "clients": [{"clientId": "new-client", "publicClient": true}],
                  "roles": {"client": {"new-client": [{"name": "new-role"}]}}
                }
                """.formatted(REALM_NAME)), "--dry-run");

        assertThat(run.output(), run.exitCode(), is(2));
        assertThat(run.output(), containsString("could not fully plan roles in realm '" + REALM_NAME + "'"));
        assertRealmUnchanged("client role of a planned client");
    }

    @Test
    void shouldReturnTwoForASecondFileOfTheSameRealm() throws Exception {
        write("1-changed.json", CHANGED);
        write("2-more.json", """
                {"enabled": true, "realm": "%s", "groups": [{"name": "another-group"}]}
                """.formatted(REALM_NAME));

        CliRun run = runCli(directory.resolve("?-*.json"), "--dry-run");

        assertThat(run.output(), run.exitCode(), is(2));
        assertThat(run.output(), containsString("additional configuration for realm '" + REALM_NAME + "'"));
        assertRealmUnchanged("second file");
    }

    private void assertRealmUnchanged(String step) {
        Snapshot now = Snapshot.of(realm());
        assertThat(step + ": changed realm fields", changedKeys(before.realm(), now.realm()), is(empty()));
        assertThat(step + ": changed clients", changedKeys(before.clients(), now.clients()), is(empty()));
        assertThat(step + ": changed groups", changedKeys(before.groups(), now.groups()), is(empty()));
        assertThat(step + ": changed roles", changedKeys(before.roles(), now.roles()), is(empty()));
    }

    private static Set<String> changedKeys(Map<String, JsonNode> first, Map<String, JsonNode> second) {
        Set<String> keys = new HashSet<>(first.keySet());
        keys.addAll(second.keySet());
        keys.removeIf(key -> Objects.equals(first.get(key), second.get(key)));
        return keys;
    }

    private Path write(String name, String content) throws IOException {
        return Files.writeString(directory.resolve(name), content);
    }

    private CliRun runCli(Path files, String... options) throws IOException, InterruptedException {
        Path output = directory.resolve("output.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--import.files.locations=" + files,
                "--import.cache.enabled=false");
        builder.command().addAll(List.of(options));
        builder.environment().putAll(Map.of(
                "KEYCLOAK_URL", System.getProperty("keycloak.url"),
                "KEYCLOAK_USER", System.getProperty("keycloak.user"),
                "KEYCLOAK_PASSWORD", System.getProperty("keycloak.password")));

        Process process = builder.redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertThat("CLI finished in time", process.waitFor(60, TimeUnit.SECONDS), is(true));
        } finally {
            process.destroyForcibly();
        }
        return new CliRun(process.exitValue(), Files.readString(output));
    }

    private RealmResource realm() {
        return keycloakProvider.getInstance().realm(REALM_NAME);
    }

    private String groupId(String name) {
        Map<String, String> ids = realm().groups().groups().stream()
                .collect(Collectors.toMap(GroupRepresentation::getName, GroupRepresentation::getId));
        assertThat(ids, hasKey(name));
        return ids.get(name);
    }

    private record CliRun(int exitCode, String output) {
        List<String> plannedChanges() {
            return PLANNED_CHANGE.matcher(output).results().map((MatchResult match) -> match.group(1)).toList();
        }
    }

    /** What the Admin API returns: the realm by field, including the checksum and remote state, the rest by ID. */
    private record Snapshot(
            Map<String, JsonNode> realm,
            Map<String, JsonNode> clients,
            Map<String, JsonNode> groups,
            Map<String, JsonNode> roles) {

        static Snapshot of(RealmResource realm) {
            return new Snapshot(
                    JSON.valueToTree(realm.toRepresentation()).properties().stream()
                            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)),
                    realm.clients().findAll().stream()
                            .collect(Collectors.toMap(ClientRepresentation::getId, JSON::valueToTree)),
                    realm.groups().groups().stream()
                            .map(group -> realm.groups().group(group.getId()).toRepresentation())
                            .collect(Collectors.toMap(GroupRepresentation::getId, JSON::valueToTree)),
                    realm.roles().list().stream()
                            .collect(Collectors.toMap(RoleRepresentation::getId, JSON::valueToTree)));
        }
    }
}
