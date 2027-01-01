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

import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Keeps the line breaks of multiline values, such as PEM keys, that are substituted into a string of a JSON file.
 *
 * <p>JSON does not allow line breaks in strings. The parser of the import files also reads YAML and would silently turn
 * them into spaces.
 */
final class JsonLineBreaks {
    private static final ObjectMapper STRICT_JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    private JsonLineBreaks() {
    }

    /**
     * @param original    the file before the substitution
     * @param substituted the file after the substitution
     * @return the substituted file with escaped line breaks in its strings. It is returned as it is if the file already
     *         had line breaks in strings, or if escaping them does not result in valid JSON.
     */
    static String escapeSubstituted(String original, String substituted) {
        String escaped = escape(substituted);
        if (escaped.equals(substituted) || !escape(original).equals(original)) {
            return substituted;
        }

        try {
            STRICT_JSON.readTree(escaped);
            return escaped;
        } catch (JacksonException e) {
            return substituted;
        }
    }

    private static String escape(String json) {
        StringBuilder result = new StringBuilder(json.length());
        boolean inString = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inString && c == '\\' && i + 1 < json.length()) {
                result.append(c).append(json.charAt(++i));
            } else if (inString && c == '\n') {
                result.append("\\n");
            } else if (inString && c == '\r') {
                result.append("\\r");
            } else {
                if (c == '"') {
                    inString = !inString;
                }
                result.append(c);
            }
        }
        return result.toString();
    }
}
