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

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ImportTimingsTest {
    private static final Map<String, String> ENVIRONMENT = Map.of("size", "1000");

    @Test
    void shouldReportASlowerScenario() {
        ImportTimings baseline = timings(ENVIRONMENT, 10, 11, 30);
        ImportTimings slower = timings(ENVIRONMENT, 17, 18, 19);

        assertThat(slower.findSlowerThan(baseline.toSummary()), is(List.of("update")));
    }

    @Test
    void shouldIgnoreNoiseAndASingleOutlier() {
        ImportTimings baseline = timings(ENVIRONMENT, 10, 11, 12);

        assertThat(timings(ENVIRONMENT, 11, 14, 60).findSlowerThan(baseline.toSummary()), is(empty()));
    }

    @Test
    void shouldNotCompareDifferentEnvironments() {
        ImportTimings baseline = timings(Map.of("size", "500"), 10);
        ImportTimings current = timings(ENVIRONMENT, 10);

        assertThrows(IllegalArgumentException.class, () -> current.findSlowerThan(baseline.toSummary()));
    }

    /** However fast the import was. */
    @Test
    void shouldRejectATruncatedOrDuplicatedResult() {
        List<String> expected = List.of("a", "b", "c");

        LargeRealm.assertComplete("clients", expected, List.of("c", "b", "a"));
        AssertionError truncated = assertThrows(AssertionError.class,
                () -> LargeRealm.assertComplete("clients", expected, List.of("a", "b")));
        assertThat(truncated.getMessage(), containsString("clients: missing"));
        AssertionError duplicated = assertThrows(AssertionError.class,
                () -> LargeRealm.assertComplete("clients", expected, List.of("a", "b", "c", "c")));
        assertThat(duplicated.getMessage(), containsString("clients: duplicates"));
    }

    private static ImportTimings timings(Map<String, String> environment, int... seconds) {
        ImportTimings timings = new ImportTimings(environment);
        for (int value : seconds) {
            timings.add("update", Duration.ofSeconds(value));
        }
        return timings;
    }
}
