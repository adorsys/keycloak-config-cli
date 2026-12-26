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

package de.adorsys.keycloak.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackagedJarIT {

    @Test
    void standardJarKeepsJavaScriptAndOmitsTestLibraries() throws IOException {
        List<String> libraries = librariesIn("keycloak-config-cli.jar");
        assertTrue(libraries.stream().anyMatch(name -> name.startsWith("js-language-")));
        assertTrue(libraries.stream().anyMatch(name -> name.startsWith("polyglot-")));
    }

    @Test
    void slimJarOmitsTheJavaScriptEngineAndTestLibraries() throws IOException {
        List<String> libraries = librariesIn("keycloak-config-cli-slim.jar");
        assertTrue(libraries.stream().noneMatch(name -> name.startsWith("js-language-")
                || name.startsWith("polyglot-") || name.startsWith("truffle-") || name.startsWith("icu4j-")));
    }

    private List<String> librariesIn(String name) throws IOException {
        String prefix = "BOOT-INF/lib/";
        try (JarFile jar = new JarFile(Path.of("target", name).toFile())) {
            assertEquals(KeycloakConfigApplication.class.getName(), jar.getManifest().getMainAttributes().getValue("Start-Class"), name);
            List<String> libraries = jar.stream()
                    .map(entry -> entry.getName())
                    .filter(path -> path.startsWith(prefix) && path.endsWith(".jar"))
                    .map(path -> path.substring(prefix.length()))
                    .toList();
            assertTrue(libraries.stream().anyMatch(lib -> lib.startsWith("keycloak-admin-client-")), name);
            List<String> testOnly = libraries.stream()
                    .filter(lib -> lib.startsWith("netty-") || lib.startsWith("mockserver-"))
                    .toList();
            assertTrue(testOnly.isEmpty(), () -> name + " includes test dependencies " + testOnly);
            return libraries;
        }
    }
}
