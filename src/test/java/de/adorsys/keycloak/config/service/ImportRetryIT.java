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

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.adorsys.keycloak.config.AbstractImportIT;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

/**
 * An import fails, the cause is removed and the next deployment imports the same file again. Every import runs the
 * packaged JAR in its own process. Documented in docs/IMPORT.md.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class ImportRetryIT extends AbstractImportIT {
    private static final String REALM_NAME = "import-retry";
    private static final String CACHE_KEY = "import-retry";
    private static final String CHECKSUM_ATTRIBUTE = "de.adorsys.keycloak.config.import-checksum-" + CACHE_KEY;

    private static final String CLIENT = "retry-client";
    private static final String ROLE = "retry-role";
    private static final String GROUP = "retry-group";
    private static final String USER = "retry-user";
    private static final String UNRELATED_GROUP = "unrelated-group";

    @TempDir
    Path directory;

    private String unrelatedGroupId;

    @BeforeEach
    void createRealmWithUnrelatedGroup() {
        RealmRepresentation realm = new RealmRepresentation();
        realm.setRealm(REALM_NAME);
        realm.setEnabled(true);
        realm.setDisplayName("Before");
        keycloakProvider.getInstance().realms().create(realm);

        GroupRepresentation group = new GroupRepresentation();
        group.setName(UNRELATED_GROUP);
        realm().groups().add(group).close();
        unrelatedGroupId = group(UNRELATED_GROUP).getId();
    }

    @AfterEach
    void removeRealm() {
        realm().remove();
    }

    @Test
    void shouldLeaveTheRealmUnchangedWhenAFileIsMalformed() throws Exception {
        Files.writeString(directory.resolve("1-valid.json"), realmFile());
        String malformed = realmFile();
        Files.writeString(directory.resolve("2-malformed.json"), malformed.substring(0, malformed.lastIndexOf('}')));

        ImportRun run = runImport(keycloakUrl(), directory.resolve("*.json"));

        assertThat(run.output(), run.exitCode(), is(1));
        assertThat(run.output(), containsString("2-malformed.json"));
        assertThat(realm().toRepresentation().getDisplayName(), is("Before"));
        assertThat(checksum(), is(nullValue()));
        assertThat(realm().clients().findByClientId(CLIENT), is(empty()));
        assertThat(roleNames(), not(hasItem(ROLE)));
        assertThat(groupNames(), contains(UNRELATED_GROUP));
        assertThat(realm().users().search(USER), is(empty()));
    }

    @Test
    void shouldFinishAPartialImportWhenTheSameFileIsImportedAgain() throws Exception {
        Path file = Files.writeString(directory.resolve("realm.json"), realmFile());

        try (FailOnceProxy proxy = new FailOnceProxy(keycloakUrl(), "POST", "/admin/realms/" + REALM_NAME + "/groups")) {
            ImportRun failed = runImport(proxy.url(), file);

            assertThat(failed.output(), failed.exitCode(), is(1));
            assertThat("requests refused by the proxy", proxy.refused(), is(1));
            assertThat(failed.output(), containsString("Error during Keycloak import"));

            // Keycloak keeps what was written before the failure
            assertThat(realm().toRepresentation().getDisplayName(), is("From file"));
            String clientId = client().getId();
            String roleId = role().getId();
            // and nothing that comes after it, including the checksum
            assertThat(groupNames(), contains(UNRELATED_GROUP));
            assertThat(realm().users().search(USER), is(empty()));
            assertThat(checksum(), is(nullValue()));

            ImportRun retried = runImport(proxy.url(), file);

            assertThat(retried.output(), retried.exitCode(), is(0));
            assertThat(client().getId(), is(clientId));
            assertThat(role().getId(), is(roleId));
            assertImported();
            String checksum = checksum();
            assertThat(checksum, is(notNullValue()));
            String groupId = group(GROUP).getId();
            String userId = user().getId();

            // without the cache, otherwise the CLI skips the realm and this run proves nothing
            ImportRun repeated = runImport(proxy.url(), file, "--import.cache.enabled=false");

            assertThat(repeated.output(), repeated.exitCode(), is(0));
            assertImported();
            assertThat(client().getId(), is(clientId));
            assertThat(role().getId(), is(roleId));
            assertThat(group(GROUP).getId(), is(groupId));
            assertThat(user().getId(), is(userId));
            assertThat(checksum(), is(checksum));
        }
    }

    @Test
    void shouldDeleteWhatAFailedImportCreatedWhenItIsNoLongerInTheFile() throws Exception {
        // the unrelated group is declared as well, but the import fails before it gets there
        Path file = Files.writeString(directory.resolve("realm.json"), """
                {
                  "realm": "%s",
                  "clients": [{"clientId": "%s", "publicClient": true}],
                  "roles": {"realm": [{"name": "%s"}], "client": {"%s": [{"name": "reader"}]}},
                  "groups": [{"name": "first-group"}, {"name": "%s", "realmRoles": ["missing-role"]}, {"name": "%s"}]
                }
                """.formatted(REALM_NAME, CLIENT, ROLE, CLIENT, GROUP, UNRELATED_GROUP));
        ImportRun failed = runImport(keycloakUrl(), file);
        assertThat(failed.output(), failed.exitCode(), is(1));
        assertThat(client().getClientId(), is(CLIENT));
        assertThat(roleNames(), hasItem(ROLE));
        assertThat(groupNames(), containsInAnyOrder("first-group", GROUP, UNRELATED_GROUP));

        Files.writeString(file, """
                {
                  "realm": "%s",
                  "clients": [{"clientId": "other-client", "publicClient": true}],
                  "roles": {"realm": [{"name": "other-role"}]},
                  "groups": [{"name": "other-group"}]
                }
                """.formatted(REALM_NAME));
        ImportRun corrected = runImport(keycloakUrl(), file);

        assertThat(corrected.output(), corrected.exitCode(), is(0));
        assertThat(realm().clients().findByClientId(CLIENT), is(empty()));
        assertThat(roleNames(), not(hasItem(ROLE)));
        assertThat(roleNames(), hasItem("other-role"));
        assertThat(groupNames(), containsInAnyOrder("other-group", UNRELATED_GROUP));
        assertThat(group(UNRELATED_GROUP).getId(), is(unrelatedGroupId));
    }

    @Test
    void shouldImportThePreviousFileAgainAfterAFailedImport() throws Exception {
        String previous = """
                {"realm": "%s", "displayName": "Previous", "clients": [{"clientId": "previous-client", "publicClient": true}]}
                """.formatted(REALM_NAME);
        Path file = Files.writeString(directory.resolve("realm.json"), previous);
        ImportRun first = runImport(keycloakUrl(), file);
        assertThat(first.output(), first.exitCode(), is(0));
        String previousClientId = realm().clients().findByClientId("previous-client").get(0).getId();
        String previousChecksum = checksum();

        Files.writeString(file, """
                {
                  "realm": "%s",
                  "displayName": "Failed",
                  "clients": [{"clientId": "previous-client", "publicClient": true}, {"clientId": "%s", "publicClient": true}],
                  "groups": [{"name": "%s", "realmRoles": ["missing-role"]}]
                }
                """.formatted(REALM_NAME, CLIENT, GROUP));
        ImportRun failed = runImport(keycloakUrl(), file);
        assertThat(failed.output(), failed.exitCode(), is(1));
        assertThat(client().getClientId(), is(CLIENT));
        assertThat(checksum(), is(nullValue()));

        Files.writeString(file, previous);
        ImportRun restored = runImport(keycloakUrl(), file);

        assertThat(restored.output(), restored.exitCode(), is(0));
        assertThat(realm().toRepresentation().getDisplayName(), is("Previous"));
        assertThat(realm().clients().findByClientId(CLIENT), is(empty()));
        assertThat(realm().clients().findByClientId("previous-client").get(0).getId(), is(previousClientId));
        assertThat(checksum(), is(previousChecksum));
    }

    private void assertImported() {
        assertThat(realm().toRepresentation().getDisplayName(), is("From file"));
        assertThat(client().getRedirectUris(), contains("https://retry.example.com/*"));
        assertThat(groupNames(), containsInAnyOrder(UNRELATED_GROUP, GROUP));
        assertThat(group(UNRELATED_GROUP).getId(), is(unrelatedGroupId));
        assertThat(realm().groups().group(group(GROUP).getId()).roles().realmLevel().listAll()
                .stream().map(RoleRepresentation::getName).toList(), contains(ROLE));
        assertThat(realm().users().get(user().getId()).groups()
                .stream().map(GroupRepresentation::getName).toList(), contains(GROUP));
    }

    /** The CLI imports the client and the role before the group, and the user after it. */
    private static String realmFile() {
        return """
                {
                  "enabled": true,
                  "realm": "%s",
                  "displayName": "From file",
                  "clients": [
                    {"clientId": "%s", "publicClient": true, "redirectUris": ["https://retry.example.com/*"]}
                  ],
                  "roles": {"realm": [{"name": "%s"}]},
                  "groups": [{"name": "%s", "realmRoles": ["%s"]}],
                  "users": [{"username": "%s", "enabled": true, "groups": ["%s"]}]
                }
                """.formatted(REALM_NAME, CLIENT, ROLE, GROUP, ROLE, USER, GROUP);
    }

    private ImportRun runImport(String keycloakUrl, Path files, String... options) throws IOException, InterruptedException {
        Path output = directory.resolve("output.log");
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", Path.of("target", "keycloak-config-cli.jar").toString(),
                "--import.files.locations=" + files,
                "--import.cache.key=" + CACHE_KEY);
        builder.command().addAll(List.of(options));
        builder.environment().putAll(Map.of(
                "KEYCLOAK_URL", keycloakUrl,
                "KEYCLOAK_USER", System.getProperty("keycloak.user"),
                "KEYCLOAK_PASSWORD", System.getProperty("keycloak.password")));

        Process process = builder.redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertThat("import finished in time", process.waitFor(60, TimeUnit.SECONDS), is(true));
        } finally {
            process.destroyForcibly();
        }
        return new ImportRun(process.exitValue(), Files.readString(output));
    }

    private static String keycloakUrl() {
        return System.getProperty("keycloak.url");
    }

    private RealmResource realm() {
        return keycloakProvider.getInstance().realm(REALM_NAME);
    }

    private ClientRepresentation client() {
        List<ClientRepresentation> clients = realm().clients().findByClientId(CLIENT);
        assertThat(clients, hasSize(1));
        return clients.get(0);
    }

    private RoleRepresentation role() {
        return realm().roles().get(ROLE).toRepresentation();
    }

    private UserRepresentation user() {
        List<UserRepresentation> users = realm().users().search(USER);
        assertThat(users, hasSize(1));
        return users.get(0);
    }

    private GroupRepresentation group(String name) {
        return realm().groups().groups().stream().filter(group -> name.equals(group.getName())).findFirst().orElseThrow();
    }

    private List<String> groupNames() {
        return realm().groups().groups().stream().map(GroupRepresentation::getName).toList();
    }

    private List<String> roleNames() {
        return realm().roles().list().stream().map(RoleRepresentation::getName).toList();
    }

    private String checksum() {
        return realm().toRepresentation().getAttributes().get(CHECKSUM_ATTRIBUTE);
    }

    private record ImportRun(int exitCode, String output) {
    }

    /** Passes every request on to Keycloak, except the first one that matches: that one gets a 500 and is not sent. */
    private static final class FailOnceProxy implements AutoCloseable {
        /** Set by the HTTP client or server itself. */
        private static final Set<String> SKIPPED_HEADERS = Set.of(
                "connection", "content-length", "expect", "host", "http2-settings", "transfer-encoding", "upgrade");

        private final URI keycloak;
        private final String method;
        private final String path;
        private final AtomicBoolean armed = new AtomicBoolean(true);
        private final AtomicInteger refused = new AtomicInteger();
        private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
        private final ExecutorService executor = Executors.newCachedThreadPool();
        private final HttpServer server;

        FailOnceProxy(String keycloakUrl, String method, String path) throws IOException {
            this.keycloak = URI.create(keycloakUrl);
            this.method = method;
            this.path = path;
            this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            this.server.setExecutor(executor);
            this.server.createContext("/", this::handle);
            this.server.start();
        }

        String url() {
            return "http://localhost:" + server.getAddress().getPort() + keycloak.getPath();
        }

        int refused() {
            return refused.get();
        }

        private void handle(HttpExchange exchange) throws IOException {
            try (exchange) {
                if (method.equals(exchange.getRequestMethod()) && exchange.getRequestURI().getPath().endsWith(path)
                        && armed.compareAndSet(true, false)) {
                    refused.incrementAndGet();
                    exchange.getRequestBody().readAllBytes();
                    respond(exchange, 500, "{\"error\":\"refused by the test\"}".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                forward(exchange);
            }
        }

        private void forward(HttpExchange exchange) throws IOException {
            HttpRequest.Builder request = HttpRequest.newBuilder(keycloak.resolve(exchange.getRequestURI().toString()))
                    .method(exchange.getRequestMethod(),
                            HttpRequest.BodyPublishers.ofByteArray(exchange.getRequestBody().readAllBytes()));
            exchange.getRequestHeaders().forEach((name, values) -> {
                if (!SKIPPED_HEADERS.contains(name.toLowerCase())) {
                    values.forEach(value -> request.header(name, value));
                }
            });

            try {
                HttpResponse<byte[]> response = client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
                response.headers().map().forEach((name, values) -> {
                    if (!SKIPPED_HEADERS.contains(name.toLowerCase())) {
                        exchange.getResponseHeaders().put(name, values);
                    }
                });
                respond(exchange, response.statusCode(), response.body());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException(e);
            }
        }

        private static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                exchange.getResponseBody().write(body);
            }
        }

        @Override
        public void close() {
            server.stop(0);
            executor.shutdownNow();
        }
    }
}
