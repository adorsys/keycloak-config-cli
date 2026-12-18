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

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;

class YamlFragmentIncludesTest {

    private static final String PREFIX = "$(";
    private static final String SUFFIX = ")";

    private static final String FLOWS_PLACEHOLDER = "$(file:UTF-8:config/fragments/flows-dev.yml)";

    // the fragment of the issue: a comment in column 0 above list items that are indented by two spaces
    private static final String INDENTED_FRAGMENT = """
            # fragment for dev
              - alias: dev-only-flow
                providerId: basic-flow
                topLevel: true
                builtIn: false
                authenticationExecutions: []
            """;

    private static final String SHARED = """
            realm: demo
            authenticationFlows:
              $(file:UTF-8:config/fragments/flows-dev.yml)
              - alias: shared-flow
                providerId: basic-flow
                topLevel: true
                builtIn: false
                authenticationExecutions: []
            """;

    @Test
    void shouldIncludeListItemsOfTheIssueExample() {
        String expanded = YamlFragmentIncludes.expand(SHARED, PREFIX, SUFFIX, resolver(INDENTED_FRAGMENT));

        assertThat(flowAliases(expanded)).containsExactly("dev-only-flow", "shared-flow");
        Map<String, Object> devFlow = flows(expanded).get(0);
        assertThat(devFlow).containsEntry("providerId", "basic-flow").containsEntry("topLevel", true);
    }

    @Test
    void shouldIncludeListItemsWrittenInColumnZero() {
        String fragment = """
                - alias: dev-only-flow
                  providerId: basic-flow
                - alias: second-dev-flow
                  providerId: basic-flow
                """;

        String expanded = YamlFragmentIncludes.expand(SHARED, PREFIX, SUFFIX, resolver(fragment));

        assertThat(flowAliases(expanded)).containsExactly("dev-only-flow", "second-dev-flow", "shared-flow");
    }

    @Test
    void shouldIncludeListItemsAfterInlineItems() {
        String content = """
                realm: demo
                authenticationFlows:
                  - alias: shared-flow
                  $(file:UTF-8:config/fragments/flows-dev.yml)
                clients:
                  - clientId: app
                """;

        String expanded = YamlFragmentIncludes.expand(content, PREFIX, SUFFIX, resolver(INDENTED_FRAGMENT));

        assertThat(flowAliases(expanded)).containsExactly("shared-flow", "dev-only-flow");
        assertThat(load(expanded)).containsKey("clients");
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldIncludeListItemsIntoNestedLists() {
        String content = """
                realm: demo
                roles:
                  realm:
                    $(file:UTF-8:roles.yml)
                """;
        String fragment = "- name: role-a\n- name: role-b\n";

        String expanded = YamlFragmentIncludes.expand(content, PREFIX, SUFFIX, resolver(fragment));

        Map<String, Object> roles = (Map<String, Object>) load(expanded).get("roles");
        assertThat((List<Object>) roles.get("realm")).hasSize(2);
    }

    @Test
    void shouldKeepWindowsLineEndingsWorking() {
        String content = SHARED.replace("\n", "\r\n");
        String fragment = INDENTED_FRAGMENT.replace("\n", "\r\n");

        String expanded = YamlFragmentIncludes.expand(content, PREFIX, SUFFIX, resolver(fragment));

        assertThat(flowAliases(expanded)).containsExactly("dev-only-flow", "shared-flow");
    }

    @Test
    void shouldLeaveInlineFileSubstitutionsForScalarSubstitution() {
        // PEM keys and other multi-line values are substituted after parsing (#1656), so the raw text is unchanged
        String content = """
                realm: demo
                components:
                  privateKey: $(file:UTF-8:key.pem)
                """;

        String expanded = YamlFragmentIncludes.expand(content, PREFIX, SUFFIX, resolver("-----BEGIN KEY-----\nabc\n-----END KEY-----"));

        assertThat(expanded).isEqualTo(content);
    }

    @Test
    void shouldLeaveStandaloneSubstitutionsThatAreNoListAlone() {
        String content = """
                realm: demo
                displayName:
                  $(file:UTF-8:name.txt)
                """;

        assertThat(YamlFragmentIncludes.expand(content, PREFIX, SUFFIX, resolver("My Realm"))).isEqualTo(content);
        assertThat(YamlFragmentIncludes.expand(content, PREFIX, SUFFIX, resolver("-----BEGIN KEY-----\nabc")))
                .isEqualTo(content);
    }

    @Test
    void shouldLeaveSubstitutionsInBlockScalarsAlone() {
        String content = """
                realm: demo
                components:
                  org.keycloak.keys.KeyProvider:
                    - name: notes
                      config:
                        description:
                          - |-
                            $(file:UTF-8:notes.md)
                        summary: |
                          Notes:

                          $(file:UTF-8:notes.md)
                """;

        String expanded = YamlFragmentIncludes.expand(content, PREFIX, SUFFIX, resolver("- first point\n- second point"));

        assertThat(expanded).isEqualTo(content);
    }

    @Test
    void shouldLeaveSubstitutionsInBlockScalarsWithCommentedHeaderAlone() {
        String content = """
                realm: demo
                attributes:
                  note: |- # kept as text
                    $(file:UTF-8:notes.md)
                  summary: > # folded
                    $(file:UTF-8:notes.md)
                """;

        String expanded = YamlFragmentIncludes.expand(content, PREFIX, SUFFIX, resolver("  - first point\n  - second point\n"));

        assertThat(expanded).isEqualTo(content);
    }

    @Test
    void shouldLeaveUnresolvedSubstitutionsAlone() {
        String expanded = YamlFragmentIncludes.expand(SHARED, PREFIX, SUFFIX, UnaryOperator.identity());

        assertThat(expanded).isEqualTo(SHARED);
    }

    @Test
    void shouldIgnoreOtherLookups() {
        String content = """
                realm: demo
                authenticationFlows:
                  $(env:FLOWS)
                """;

        String expanded = YamlFragmentIncludes.expand(content, PREFIX, SUFFIX, placeholder -> {
            throw new AssertionError("must not resolve " + placeholder);
        });

        assertThat(expanded).isEqualTo(content);
    }

    @Test
    void shouldUseTheConfiguredPrefixAndSuffix() {
        String content = SHARED.replace(FLOWS_PLACEHOLDER, "${file:UTF-8:config/fragments/flows-dev.yml}");

        String expanded = YamlFragmentIncludes.expand(content, "${", "}", placeholder -> {
            assertThat(placeholder).isEqualTo("${file:UTF-8:config/fragments/flows-dev.yml}");
            return INDENTED_FRAGMENT;
        });

        assertThat(flowAliases(expanded)).containsExactly("dev-only-flow", "shared-flow");
    }

    @Test
    void shouldPassNestedPlaceholdersToTheResolver() {
        String content = SHARED.replace(FLOWS_PLACEHOLDER, "$(file:UTF-8:config/fragments/flows-$(env:STAGE).yml)");

        String expanded = YamlFragmentIncludes.expand(content, PREFIX, SUFFIX, placeholder -> {
            assertThat(placeholder).isEqualTo("$(file:UTF-8:config/fragments/flows-$(env:STAGE).yml)");
            return INDENTED_FRAGMENT;
        });

        assertThat(flowAliases(expanded)).containsExactly("dev-only-flow", "shared-flow");
    }

    @Test
    void shouldRecognizeYamlSequences() {
        assertThat(YamlFragmentIncludes.isYamlSequence("# comment\n\n  - a")).isTrue();
        assertThat(YamlFragmentIncludes.isYamlSequence("-\n  alias: a")).isTrue();
        assertThat(YamlFragmentIncludes.isYamlSequence("-----BEGIN CERTIFICATE-----")).isFalse();
        assertThat(YamlFragmentIncludes.isYamlSequence("key: value")).isFalse();
        assertThat(YamlFragmentIncludes.isYamlSequence("# only a comment")).isFalse();
    }

    private static UnaryOperator<String> resolver(String fragment) {
        return placeholder -> placeholder.startsWith("$(file:") || placeholder.startsWith("${file:") ? fragment : placeholder;
    }

    private static Map<String, Object> load(String yaml) {
        return new Yaml().load(yaml);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> flows(String yaml) {
        return (List<Map<String, Object>>) load(yaml).get("authenticationFlows");
    }

    private static List<Object> flowAliases(String yaml) {
        return flows(yaml).stream().map(flow -> flow.get("alias")).toList();
    }
}
