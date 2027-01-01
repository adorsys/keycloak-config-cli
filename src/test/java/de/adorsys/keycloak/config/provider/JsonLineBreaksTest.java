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

package de.adorsys.keycloak.config.provider;

import org.junit.jupiter.api.Test;

import static de.adorsys.keycloak.config.provider.JsonLineBreaks.escapeSubstituted;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class JsonLineBreaksTest {
    private static final String ORIGINAL = "{\n  \"key\": \"$(file:key.pem)\"\n}\n";

    @Test
    void shouldEscapeLineBreaksInSubstitutedStrings() {
        assertThat(escapeSubstituted(ORIGINAL, "{\n  \"key\": \"BEGIN\nabc\r\nEND\n\"\n}\n"),
                is("{\n  \"key\": \"BEGIN\\nabc\\r\\nEND\\n\"\n}\n"));
    }

    @Test
    void shouldKeepEscapedValuesAndLineBreaksOutsideStrings() {
        String substituted = "{\n  \"key\": \"a\\n \\\"quoted\\\" \\\\\",\n  \"uris\": [\n\"x\",\n\"y\"\n]\n}\n";

        assertThat(escapeSubstituted(ORIGINAL, substituted), is(substituted));
    }

    @Test
    void shouldNotChangeAFileThatAlreadyHasLineBreaksInStrings() {
        String original = "{\"text\": \"two\nlines\", \"key\": \"$(file:key.pem)\"}";
        String substituted = "{\"text\": \"two\nlines\", \"key\": \"BEGIN\nEND\"}";

        assertThat(escapeSubstituted(original, substituted), is(substituted));
    }

    @Test
    void shouldNotChangeAFileThatIsNotJsonAfterwards() {
        String substituted = "{\"key\": \"an \"unescaped\" quote\nand a line break\"}";

        assertThat(escapeSubstituted(ORIGINAL, substituted), is(substituted));
    }
}
