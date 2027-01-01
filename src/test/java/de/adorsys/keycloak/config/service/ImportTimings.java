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
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;

/** Repeated measurements of a benchmark, and how they compare with an earlier summary. Contains no realm data. */
final class ImportTimings {
    /**
     * A median that is 50 percent higher is reported. Three runs on the same machine usually differ by much less, while
     * reading every page again for each resource costs a multiple.
     */
    static final double THRESHOLD = 1.5;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final Map<String, String> environment;
    private final Map<String, List<Duration>> samples = new LinkedHashMap<>();

    /** @param environment everything that has to be equal to compare two summaries, such as the size and versions */
    ImportTimings(Map<String, String> environment) {
        this.environment = Map.copyOf(environment);
    }

    void add(String scenario, Duration duration) {
        samples.computeIfAbsent(scenario, key -> new ArrayList<>()).add(duration);
    }

    private static long medianMillis(List<Duration> durations) {
        List<Long> sorted = durations.stream().map(Duration::toMillis).sorted().toList();
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(middle) : (sorted.get(middle - 1) + sorted.get(middle)) / 2;
    }

    ObjectNode toSummary() {
        ObjectNode summary = JSON.createObjectNode();
        summary.set("environment", JSON.valueToTree(environment));
        ArrayNode results = summary.putArray("results");
        samples.forEach((scenario, durations) -> {
            ObjectNode result = results.addObject().put("scenario", scenario).put("medianMillis", medianMillis(durations));
            result.set("sampleMillis", JSON.valueToTree(durations.stream().map(Duration::toMillis).toList()));
        });
        return summary;
    }

    /** @return the scenarios whose median is above the threshold */
    List<String> findSlowerThan(JsonNode baseline) {
        if (!JSON.valueToTree(environment).equals(baseline.path("environment"))) {
            throw new IllegalArgumentException("The baseline is not comparable. It was measured with "
                    + baseline.path("environment") + " instead of " + environment);
        }
        return samples.entrySet().stream()
                .filter(entry -> StreamSupport.stream(baseline.path("results").spliterator(), false)
                        .filter(result -> entry.getKey().equals(result.path("scenario").asText()))
                        .anyMatch(result -> medianMillis(entry.getValue()) > THRESHOLD * result.path("medianMillis").asLong()))
                .map(Map.Entry::getKey)
                .toList();
    }
}
