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

import com.fasterxml.jackson.databind.ObjectMapper;
import de.adorsys.keycloak.config.AbstractImportIT;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.representations.idm.RealmRepresentation;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Measures imports of a large realm. Not part of the build, because its name does not end with IT. See docs/DEVELOPMENT.md.
 *
 * <p>Wrong content always fails. Slower imports are only reported, because the timings of shared machines vary.
 */
@Timeout(value = 6, unit = TimeUnit.HOURS)
class LargeRealmImportBenchmark extends AbstractImportIT {
    private static final String REALM_NAME = "large-realm-benchmark";
    private static final Path SUMMARY = Path.of("target", "large-realm-import.json");
    private static final int SIZE = Integer.getInteger("benchmark.size", 1000);
    private static final int REPEATS = Integer.getInteger("benchmark.repeats", 3);

    @TempDir
    Path directory;

    @AfterEach
    void removeRealm() {
        boolean exists = keycloakProvider.getInstance().realms().findAll().stream()
                .map(RealmRepresentation::getRealm).anyMatch(REALM_NAME::equals);
        if (exists) {
            keycloakProvider.getInstance().realm(REALM_NAME).remove();
        }
    }

    @Test
    void measure() throws Exception {
        ImportTimings timings = new ImportTimings(Map.of(
                "size", String.valueOf(SIZE),
                "repeats", String.valueOf(REPEATS),
                "keycloak", String.valueOf(System.getProperty("keycloak.version")),
                "adminClient", String.valueOf(System.getProperty("keycloak.client.version")),
                "java", System.getProperty("java.version"),
                "processors", String.valueOf(Runtime.getRuntime().availableProcessors())));
        LargeRealm largeRealm = new LargeRealm(REALM_NAME, SIZE);

        for (int i = 0; i < REPEATS; i++) {
            removeRealm();
            Path initial = largeRealm.write(directory, false);
            timings.add("initial import, cache on", LargeRealm.runImport(initial, true));
            timings.add("unchanged file, cache on", LargeRealm.runImport(initial, true));
            timings.add("unchanged file, cache off", LargeRealm.runImport(initial, false));
            largeRealm.verify(keycloakProvider.getInstance().realm(REALM_NAME), false);

            timings.add("small update, cache on", LargeRealm.runImport(largeRealm.write(directory, true), true));
            largeRealm.verify(keycloakProvider.getInstance().realm(REALM_NAME), true);
        }

        ObjectMapper json = new ObjectMapper();
        String summary = json.writerWithDefaultPrettyPrinter().writeValueAsString(timings.toSummary());
        Files.writeString(SUMMARY, summary);
        System.out.println(summary);

        String baseline = System.getProperty("benchmark.baseline");
        if (baseline != null) {
            List<String> slower = timings.findSlowerThan(json.readTree(Path.of(baseline).toFile()));
            System.out.println(slower.isEmpty() ? "Not slower than the baseline" : "SLOWER than the baseline: " + slower);
        }
    }
}
