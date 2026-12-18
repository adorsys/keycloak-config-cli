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

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * Expands file substitutions that include YAML list items into a YAML document before it is parsed (#1797).
 *
 * <p>Since 6.6.0, YAML files are parsed first and substitutions are applied to each scalar, so a substitution can no
 * longer add structure to a document. Up to 6.5.1, a file substitution standing on its own line could add list items
 * to a list, for example environment-specific authentication flows:
 *
 * <pre>
 * authenticationFlows:
 *   $(file:UTF-8:config/fragments/flows-$(env:STAGE).yml)
 *   - alias: shared-flow
 * </pre>
 *
 * <p>Such a substitution is expanded into the raw text again when
 * <ul>
 *     <li>it is the only content of its line and not the content of a block scalar ({@code |} or {@code >}),
 *     and</li>
 *     <li>the included content is a YAML sequence: its first line that is neither blank nor a comment starts with
 *     {@code "- "}.</li>
 * </ul>
 * The included lines are re-indented to the column of the substitution, whatever indentation the included file uses.
 * Every other substitution, for example a PEM key in {@code privateKey: $(file:UTF-8:key.pem)}, is still applied to
 * the parsed scalar, so the multi-line handling of 6.6.0 is kept.
 */
final class YamlFragmentIncludes {

    private static final String FILE_LOOKUP = "file:";
    // "|" or ">", optional indentation and chomping indicators, and an optional comment, as in "note: |- # text"
    private static final Pattern BLOCK_SCALAR_HEADER = Pattern.compile("(^|[\\s:-])[|>][1-9+-]{0,2}(\\s+#.*)?$");

    private YamlFragmentIncludes() {
    }

    static String expand(String content, String prefix, String suffix, UnaryOperator<String> resolver) {
        if (content == null || content.indexOf(prefix + FILE_LOOKUP) < 0) return content;

        String[] lines = content.split("\n", -1);
        StringBuilder result = new StringBuilder(content.length());
        // indentation of the line that opened the current block scalar, or -1 outside of block scalars
        int blockScalarIndentation = -1;
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) result.append('\n');
            String line = lines[i];
            if (line.isBlank()) {
                result.append(line);
                continue;
            }

            int indentation = leadingWhitespace(line);
            if (blockScalarIndentation >= 0 && indentation > blockScalarIndentation) {
                // the content of a block scalar (for example a PEM key below "privateKey: |") is text, never structure
                result.append(line);
                continue;
            }

            blockScalarIndentation = BLOCK_SCALAR_HEADER.matcher(line.stripTrailing()).find() ? indentation : -1;
            result.append(expandLine(line, prefix, suffix, resolver));
        }
        return result.toString();
    }

    private static String expandLine(String line, String prefix, String suffix, UnaryOperator<String> resolver) {
        String withoutCarriageReturn = line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
        String placeholder = withoutCarriageReturn.strip();
        if (!placeholder.startsWith(prefix + FILE_LOOKUP) || !placeholder.endsWith(suffix)) return line;

        String resolved = resolver.apply(placeholder);
        if (resolved == null || resolved.equals(placeholder) || !isYamlSequence(resolved)) return line;

        String indentation = withoutCarriageReturn.substring(0, withoutCarriageReturn.indexOf(placeholder));
        return indent(resolved, indentation);
    }

    static boolean isYamlSequence(String fragment) {
        return fragment.lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .findFirst()
                .map(line -> line.startsWith("- ") || line.equals("-"))
                .orElse(false);
    }

    /**
     * Removes the common indentation of the fragment and puts {@code indentation} in front of every line.
     */
    static String indent(String fragment, String indentation) {
        List<String> lines = new ArrayList<>(List.of(fragment.split("\\R", -1)));
        while (!lines.isEmpty() && lines.get(lines.size() - 1).isBlank()) {
            lines.remove(lines.size() - 1);
        }

        // comments do not count: a file often starts with a comment in column 0 above indented list items
        int commonIndentation = lines.stream()
                .filter(line -> !line.isBlank() && !line.strip().startsWith("#"))
                .mapToInt(YamlFragmentIncludes::leadingWhitespace)
                .min()
                .orElse(0);

        StringBuilder indented = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) indented.append('\n');
            String line = lines.get(i);
            if (line.isBlank()) continue;
            int removed = Math.min(commonIndentation, leadingWhitespace(line));
            indented.append(indentation).append(line.substring(removed));
        }
        return indented.toString();
    }

    private static int leadingWhitespace(String line) {
        int count = 0;
        while (count < line.length() && Character.isWhitespace(line.charAt(count))) {
            count++;
        }
        return count;
    }
}
