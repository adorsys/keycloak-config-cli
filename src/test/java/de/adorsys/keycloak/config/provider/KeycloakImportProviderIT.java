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

package de.adorsys.keycloak.config.provider;

import de.adorsys.keycloak.config.AbstractImportTest;
import de.adorsys.keycloak.config.exception.InvalidImportException;
import de.adorsys.keycloak.config.model.KeycloakImport;
import de.adorsys.keycloak.config.model.RealmImport;
import org.apache.commons.io.IOUtils;
import org.apache.http.client.utils.URIBuilder;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockserver.client.MockServerClient;
import org.mockserver.model.HttpRequest;
import org.mockserver.model.HttpResponse;
import org.mockserver.springtest.MockServerTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockserver.model.Header.header;
import static org.mockserver.model.HttpRequest.request;
import static org.mockserver.model.HttpResponse.response;

@MockServerTest("mockServerUrl=http://localhost:${mockServerPort}")
@TestPropertySource(properties = "import.var-substitution.enabled=true")
@SuppressWarnings({"java:S5976"})
class KeycloakImportProviderIT extends AbstractImportTest {
    private MockServerClient mockServerClient;

    @Test
    void shouldPreserveMultilineFileSubstitutionInYamlBlockScalar() throws IOException {
        String expectedPrivateKey = "-----BEGIN PRIVATE KEY-----\nline-one\nline-two\n-----END PRIVATE KEY-----\n";
        Path privateKeyFile = Files.createTempFile("keycloak-config-cli-private-key", ".pem");
        Files.writeString(privateKeyFile, expectedPrivateKey);

        Path importFile = Files.createTempFile("keycloak-config-cli-key-provider", ".yaml");
        Files.writeString(importFile, """
                realm: kccli-1656-repro
                components:
                  org.keycloak.keys.KeyProvider:
                    - name: repro
                      providerId: rsa
                      config:
                        privateKey:
                          - |-
                            $(file:UTF-8:%s)
                """.formatted(privateKeyFile));

        String location = "file:" + importFile.toAbsolutePath();
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);

        assertThat(keycloakImport.getRealmImports().get(location).values().iterator().next()
                        .get(0).getComponents().get("org.keycloak.keys.KeyProvider").get(0).getConfig().get("privateKey"),
                contains(expectedPrivateKey));
    }

    @Test
    void shouldParseStructuredYamlSubstitutionInMultiDocumentFile() throws IOException {
        String property = "kcc.junit.structured-redirect-uris";
        System.setProperty(property, "[\"https://a/cb\", \"https://b/cb\"]");

        try {
            Path importFile = Files.createTempFile("keycloak-config-cli-structured-substitution", ".yaml");
            Files.writeString(importFile, """
                    realm: kccli-1796-first
                    clients:
                      - clientId: c1
                        redirectUris: "$(sys:%s)"
                    ---
                    realm: kccli-1796-second
                    """.formatted(property));

            String location = "file:" + importFile.toAbsolutePath();
            List<RealmImport> realmImports = keycloakImportProvider.readFromLocations(location)
                    .getRealmImports().get(location).values().iterator().next();

            assertThat(realmImports, hasSize(2));
            assertThat(realmImports.get(0).getClients().get(0).getRedirectUris(),
                    contains("https://a/cb", "https://b/cb"));
            assertThat(realmImports.get(1).getRealm(), is("kccli-1796-second"));
        } finally {
            System.clearProperty(property);
        }
    }

    @Test
    void shouldKeepTaggedYamlSubstitutionAsStringWhileParsingOtherStructuredValues(@TempDir Path directory)
            throws IOException {
        String jwks = "{\"keys\": []}";
        String redirectUris = "[\"https://a/cb\", \"https://b/cb\"]";
        String jwksProperty = "kcc.junit.yaml-string-jwks";
        String redirectProperty = "kcc.junit.yaml-string-redirects";
        System.setProperty(jwksProperty, jwks);
        System.setProperty(redirectProperty, redirectUris);

        try {
            Path importFile = Files.writeString(directory.resolve("realm.yaml"), """
                    realm: kccli-1870
                    clients:
                      - clientId: example
                        attributes:
                          jwks.string: !string '$(sys:%s)'
                          arrayText: !string '$(sys:%s)'
                        redirectUris: '$(sys:%s)'
                    """.formatted(jwksProperty, redirectProperty, redirectProperty));

            String location = "file:" + importFile.toAbsolutePath();
            RealmImport realmImport = keycloakImportProvider.readFromLocations(location)
                    .getRealmImports().get(location).values().iterator().next().get(0);

            assertThat(realmImport.getClients().get(0).getAttributes(), hasEntry("jwks.string", jwks));
            assertThat(realmImport.getClients().get(0).getAttributes(), hasEntry("arrayText", redirectUris));
            assertThat(realmImport.getClients().get(0).getRedirectUris(), contains("https://a/cb", "https://b/cb"));
        } finally {
            System.clearProperty(jwksProperty);
            System.clearProperty(redirectProperty);
        }
    }

    @Test
    void shouldPointToStringTagWhenUntaggedJsonTextDoesNotFitAStringField(@TempDir Path directory) throws IOException {
        String jwksProperty = "kcc.junit.yaml-untagged-jwks";
        System.setProperty(jwksProperty, "{\"keys\": []}");

        try {
            Path importFile = Files.writeString(directory.resolve("realm.yaml"), """
                    realm: kccli-1870
                    clients:
                      - clientId: example
                        attributes:
                          jwks.string: '$(sys:%s)'
                    """.formatted(jwksProperty));

            String location = "file:" + importFile.toAbsolutePath();
            InvalidImportException exception = assertThrows(InvalidImportException.class,
                    () -> keycloakImportProvider.readFromLocations(location));

            assertThat(exception.getMessage(), containsString("tag it with !string to keep it as text"));
        } finally {
            System.clearProperty(jwksProperty);
        }
    }

    @Test
    void shouldKeepBracketPrefixedYamlSubstitutionAsString() throws IOException {
        String property = "kcc.junit.bracket-display-name";
        System.setProperty(property, "[Test] Portal");

        try {
            Path importFile = Files.createTempFile("keycloak-config-cli-bracket-substitution", ".yaml");
            Files.writeString(importFile, """
                    realm: kccli-1796-bracket
                    displayName: "$(sys:%s)"
                    enabled: true
                    """.formatted(property));

            String location = "file:" + importFile.toAbsolutePath();
            RealmImport realmImport = keycloakImportProvider.readFromLocations(location)
                    .getRealmImports().get(location).values().iterator().next().get(0);

            assertThat(realmImport.getDisplayName(), is("[Test] Portal"));
            assertThat(realmImport.isEnabled(), is(true));
        } finally {
            System.clearProperty(property);
        }
    }

    @Test
    void shouldIncludeYamlListItemsFromFileSubstitution() throws IOException {
        Path fragmentFile = Files.createTempFile("keycloak-config-cli-flows-fragment", ".yml");
        Files.writeString(fragmentFile, """
                # fragment for dev
                  - alias: dev-only-flow
                    providerId: basic-flow
                    topLevel: true
                    builtIn: false
                    authenticationExecutions: []
                """);

        Path importFile = Files.createTempFile("keycloak-config-cli-flows-shared", ".yml");
        Files.writeString(importFile, """
                realm: yaml-file-fragment-1797
                authenticationFlows:
                  $(file:UTF-8:%s)
                  - alias: shared-flow
                    providerId: basic-flow
                    topLevel: true
                    builtIn: false
                    authenticationExecutions: []
                """.formatted(fragmentFile));

        String location = "file:" + importFile.toAbsolutePath();
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);
        var realmImport = keycloakImport.getRealmImports().get(location).values().iterator().next().get(0);

        assertThat(realmImport.getAuthenticationFlows(), hasSize(2));
        assertThat(realmImport.getAuthenticationFlows().get(0).getAlias(), is("dev-only-flow"));
        assertThat(realmImport.getAuthenticationFlows().get(1).getAlias(), is("shared-flow"));
    }

    @Test
    void shouldKeepFileSubstitutionInBlockScalarWithCommentedHeaderAsText() throws IOException {
        // the content looks like list items, but it is the value of a block scalar and must be kept as it is
        String fragment = "  - first point\n  - second point\n";
        Path fragmentFile = Files.createTempFile("keycloak-config-cli-block-scalar-fragment", ".txt");
        Files.writeString(fragmentFile, fragment);

        Path importFile = Files.createTempFile("keycloak-config-cli-block-scalar-comment", ".yml");
        Files.writeString(importFile, """
                realm: yaml-block-scalar-comment-1797
                attributes:
                  note: |- # kept as text
                    $(file:UTF-8:%s)
                """.formatted(fragmentFile));

        String location = "file:" + importFile.toAbsolutePath();
        RealmImport realmImport = keycloakImportProvider.readFromLocations(location)
                .getRealmImports().get(location).values().iterator().next().get(0);

        assertThat(realmImport.getAttributes().get("note"), is(fragment));
    }

    @Test
    void shouldReadLocalFile() {
        String location = "classpath:import-files/import/single/0_create_realm.json";
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);

        assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
        assertThat(keycloakImport.getRealmImports().keySet(), contains(
                matchesPattern(".+/0_create_realm\\.json$")
        ));
    }

    @Test
    void shouldReadLocalFileLegacy() throws IOException {
        Path realmFile = Files.createTempFile("realm", ".json");
        Path tempFilePath = Files.writeString(realmFile, "{\"enabled\": true, \"realm\": \"realm-sorted-import\"}");

        String importPath = "file:" + tempFilePath.toAbsolutePath();
        KeycloakImport keycloakImport = keycloakImportProvider
                .readFromLocations(importPath);

        assertThat(keycloakImport.getRealmImports(), hasKey(is(importPath)));
        assertThat(keycloakImport.getRealmImports().get(importPath).keySet(), contains(importPath));
    }

    @Test
    void shouldReadLocalFilesFromDirectorySorted() {
        String location = "classpath:import-files/import/sorted/*";
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);
        assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
        assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                matchesPattern(".+/0_create_realm\\.json"),
                matchesPattern(".+/1_update_realm\\.json"),
                matchesPattern(".+/2_update_realm\\.json"),
                matchesPattern(".+/4_update_realm\\.json"),
                matchesPattern(".+/5_update_realm\\.json"),
                matchesPattern(".+/6_update_realm\\.json"),
                matchesPattern(".+/7_update_realm\\.json"),
                matchesPattern(".+/9_update_realm\\.json")
        ));
    }

    @Test
    void shouldReadLocalFilesFromDirectorySortedWithoutHiddenFilesWithRegex() {
        String location = "classpath:import-files/import/sorted/{filename:[^7]+}";
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);
        assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
        assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                matchesPattern(".+/0_create_realm\\.json"),
                matchesPattern(".+/1_update_realm\\.json"),
                matchesPattern(".+/2_update_realm\\.json"),
                matchesPattern(".+/4_update_realm\\.json"),
                matchesPattern(".+/5_update_realm\\.json"),
                matchesPattern(".+/6_update_realm\\.json"),
                matchesPattern(".+/9_update_realm\\.json")
        ));
    }

    @Test
    void shouldReadLocalFilesFromWildcardPattern() {
        String location = "classpath:import-files/import/wildcard/*.json";
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);
        assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
        assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                matchesPattern(".+/0_create_realm\\.json")
        ));
    }

    @Test
    void shouldReadLocalFilesFromWildcardPatternWithDirectoryTraversal() {
        String location = "file:src/test/resources/import-files/import/../import/wildcard/*.json";
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);
        assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
        assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                matchesPattern(".+/0_create_realm\\.json")
        ));
    }

    @Test
    void shouldReadLocalFilesFromRegexPattern() {
        String location = "classpath:import-files/import/wildcard/{filename:.+.json}";
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);
        assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
        assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                matchesPattern(".+/0_create_realm\\.json")
        ));
    }

    @Test
    void shouldReadLocalFilesFromDoubleWildcardPattern() {
        String location = "classpath:import-files/import/wildcard/**/*.json";
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);
        assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
        assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                matchesPattern(".+/0_create_realm\\.json"),
                matchesPattern(".+/another/directory/1_update_realm\\.json"),
                matchesPattern(".+/another/directory/2_update_realm\\.json"),
                matchesPattern(".+/another/directory/3_update_realm\\.json"),
                matchesPattern(".+/sub/directory/4_update_realm\\.json"),
                matchesPattern(".+/sub/directory/5_update_realm\\.json"),
                matchesPattern(".+/sub/directory/6_update_realm\\.json")
        ));
    }

    @Test
    void shouldReadLocalFilesFromManyDirectories() {
        String location1 = "classpath:import-files/import/wildcard/sub/**";
        String location2 = "classpath:import-files/import/wildcard/another/**/*.json";
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location1, location2);
        assertThat(keycloakImport.getRealmImports().keySet(), contains(is(location1), is(location2)));
        assertThat(keycloakImport.getRealmImports().get(location1).keySet(), contains(
                matchesPattern(".+/sub/directory/4_update_realm\\.json"),
                matchesPattern(".+/sub/directory/5_update_realm\\.json"),
                matchesPattern(".+/sub/directory/6_update_realm\\.json"),
                matchesPattern(".+/sub/directory/7_update_realm\\.yaml")
        ));
        assertThat(keycloakImport.getRealmImports().get(location2).keySet(), contains(
                matchesPattern(".+/another/directory/1_update_realm\\.json"),
                matchesPattern(".+/another/directory/2_update_realm\\.json"),
                matchesPattern(".+/another/directory/3_update_realm\\.json")
        ));
    }

    @Test
    void shouldReadLocalFilesFromZipArchive() {
        String location = "zip:file:src/test/resources/import-files/import/zip/realm-import.zip!/**/*";
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);

        assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
        assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                matchesPattern(".+/0_create_realm\\.json$"),
                matchesPattern(".+/1_update_realm\\.json$"),
                matchesPattern(".+/2_update_realm\\.json$"),
                matchesPattern(".+/3_update_realm\\.json$"),
                matchesPattern(".+/4_update_realm\\.json$"),
                matchesPattern(".+/5_update_realm\\.json$")
        ));
    }

    @Test
    void shouldReadLocalFilesFromZipArchiveWithRegex() {
        String location = "zip:file:src/test/resources/import-files/import/zip/realm-import.zip!/**/{filename:[^3]+.json}";
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);

        assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
        assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                matchesPattern(".+/0_create_realm\\.json$"),
                matchesPattern(".+/1_update_realm\\.json$"),
                matchesPattern(".+/2_update_realm\\.json$"),
                matchesPattern(".+/4_update_realm\\.json$"),
                matchesPattern(".+/5_update_realm\\.json$")
        ));
    }

    @Test
    void shouldFailOnDirectory() {
        InvalidImportException exception = assertThrows(InvalidImportException.class, () -> keycloakImportProvider.readFromLocations("classpath:import-files/import/"));

        assertThat(exception.getMessage(), is("No files matching 'classpath:import-files/import/'!"));
    }

    @Test
    void shouldFailOnUnknownPath() {
        InvalidImportException exception = assertThrows(InvalidImportException.class, () -> keycloakImportProvider.readFromLocations("classpath::"));

        assertThat(exception.getMessage(), is("Unable to proceed resource 'class path resource [:]': class path resource [:] cannot be opened because it does not exist"));
    }

    @Test
    void shouldFailOnInvalidClassPath() {
        InvalidImportException exception = assertThrows(InvalidImportException.class, () -> keycloakImportProvider.readFromLocations("classpath:/invalid/**"));

        assertThat(exception.getMessage(), is("Unable to proceed location 'classpath:/invalid/**': class path resource [invalid/] cannot be resolved to URL because it does not exist"));
    }

    @Test
    void shouldFailOnInvalidFile() {
        InvalidImportException exception = assertThrows(InvalidImportException.class, () -> keycloakImportProvider.readFromLocations("invalid"));

        assertThat(exception.getMessage(), is("Unable to proceed resource 'URL [file:invalid]': invalid (No such file or directory)"));
    }

    @Test
    void shouldReadRemoteFile() {
        mockServerClient.when(request()).respond(this::mockServerResponse);

        String location = mockServerUrl() + "/import/single/0_create_realm.json";
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);

        assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
        assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                matchesPattern(".+/0_create_realm\\.json$")
        ));
    }

    @Test
    void shouldReadRemoteFilesFromZipArchive() {
        mockServerClient.when(request()).respond(this::mockServerResponse);

        String location = "zip:" + mockServerUrl() + "/import/zip/realm-import.zip!/**/*";
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);

        assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
        assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                matchesPattern(".+/0_create_realm\\.json$"),
                matchesPattern(".+/1_update_realm\\.json$"),
                matchesPattern(".+/2_update_realm\\.json$"),
                matchesPattern(".+/3_update_realm\\.json$"),
                matchesPattern(".+/4_update_realm\\.json$"),
                matchesPattern(".+/5_update_realm\\.json$")
        ));
    }

    @Test
    void shouldReadRemoteFileUsingBasicAuth() {
        mockServerClient.when(
                request().withHeaders(header("Authorization", "Basic dXNlcjpwYXNzd29yZA=="))
        ).respond(this::mockServerResponse);
        mockServerClient.when(request()).respond(this::mockServerAuthorizationRequiredResponse);

        String userInfo = "user:password";
        String location = mockServerUrl(userInfo) + "/import/single/0_create_realm.json";

        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);

        assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
        assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                matchesPattern("http://\\*\\*\\*@.+/0_create_realm\\.json$")
        ));
    }

    @Test
    void shouldReadRemoteFileAndIgnoreIncompleteBasicAuth() {
        mockServerClient.when(request()).respond(this::mockServerResponse);

        String userInfo = "user";
        String location = mockServerUrl(userInfo) + "/import/single/0_create_realm.json";
        KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);

        assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
        assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                matchesPattern(".+/0_create_realm\\.json$")
        ));
    }

    private String mockServerUrl(String userInfo) {
        URIBuilder builder = new URIBuilder();
        builder.setScheme("http");
        builder.setHost(mockServerClient.remoteAddress().getAddress().getHostAddress());
        builder.setPort(mockServerClient.getPort());
        builder.setUserInfo(userInfo);
        return builder.toString();
    }


    private String mockServerUrl() {
        return mockServerUrl(null);
    }

    @Nested
    @TestPropertySource(properties = {
            "import.files.include-hidden-files=true"
    })
    class HiddenFilesTrue extends AbstractImportTest {
        @Autowired
        KeycloakImportProvider keycloakImportProvider;

        @Test
        void shouldReadLocalFilesFromDirectorySorted() {
            String location = "classpath:import-files/import/sorted/*";
            KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);

            assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
            assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                    matchesPattern(".+/.3_update_realm\\.json"),
                    matchesPattern(".+/.8_update_realm\\.json"),
                    matchesPattern(".+/0_create_realm\\.json"),
                    matchesPattern(".+/1_update_realm\\.json"),
                    matchesPattern(".+/2_update_realm\\.json"),
                    matchesPattern(".+/4_update_realm\\.json"),
                    matchesPattern(".+/5_update_realm\\.json"),
                    matchesPattern(".+/6_update_realm\\.json"),
                    matchesPattern(".+/7_update_realm\\.json"),
                    matchesPattern(".+/9_update_realm\\.json")
            ));
        }
    }

    @Nested
    @TestPropertySource(properties = {
            "import.files.excludes=**/*create*,**/4_*,src"
    })
    class Exclude extends AbstractImportTest {
        @Autowired
        KeycloakImportProvider keycloakImportProvider;

        @Test
        void shouldReadLocalFilesFromDirectorySorted() {
            String location = "classpath:import-files/import/sorted/*";
            KeycloakImport keycloakImport = keycloakImportProvider.readFromLocations(location);

            assertThat(keycloakImport.getRealmImports(), hasKey(is(location)));
            assertThat(keycloakImport.getRealmImports().get(location).keySet(), contains(
                    matchesPattern(".+/1_update_realm\\.json"),
                    matchesPattern(".+/2_update_realm\\.json"),
                    matchesPattern(".+/5_update_realm\\.json"),
                    matchesPattern(".+/6_update_realm\\.json"),
                    matchesPattern(".+/7_update_realm\\.json"),
                    matchesPattern(".+/9_update_realm\\.json")
            ));
        }
    }

    private HttpResponse mockServerResponse(HttpRequest request) throws IOException {
        return response().withBody(
                IOUtils.toByteArray(
                        new ClassPathResource(
                                "import-files" + request.getPath().getValue()
                        ).getInputStream()
                )
        );
    }

    private HttpResponse mockServerAuthorizationRequiredResponse(HttpRequest request) {
        return response().withHeader("WWW-Authenticate", "Basic realm=\"protected\"").withStatusCode(401);
    }
}
