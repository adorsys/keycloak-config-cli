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
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakConfigApplicationDefaultsTest {

    private static final Map<String, String> IMAGE = Map.of("DEFAULT_IMPORT_FILES_LOCATIONS", "file:/config/*");

    @TempDir
    Path directory;

    @Test
    void imageDefaultIsUsedWhenNothingElseIsConfigured() {
        assertThat(locations(IMAGE)).containsExactly("file:/config/*");
    }

    @Test
    void configFileReplacesImageDefault() throws IOException {
        Files.writeString(directory.resolve("application.yaml"), "import:\n  files:\n    locations: /realm/*.yaml\n");

        assertThat(locations(IMAGE)).containsExactly("/realm/*.yaml");
    }

    @Test
    void listInConfigFileReplacesImageDefault() throws IOException {
        Files.writeString(directory.resolve("application.yaml"),
                "import:\n  files:\n    locations:\n      - /a.yaml\n      - /b.yaml\n");

        assertThat(locations(IMAGE)).containsExactly("/a.yaml", "/b.yaml");
    }

    @Test
    void commandLineReplacesImageDefault() {
        assertThat(locations(IMAGE, "--import.files.locations=/cli.yaml")).containsExactly("/cli.yaml");
    }

    @Test
    void thereIsNoDefaultOutsideTheImage() {
        assertThat(locations(Map.of())).isEmpty();
    }

    @Test
    void dockerfileDoesNotSetTheLocationsThemselves() throws IOException {
        assertThat(Files.readString(Path.of("Dockerfile")))
                .contains(" DEFAULT_IMPORT_FILES_LOCATIONS=file:/config/*")
                .doesNotContain(" IMPORT_FILES_LOCATIONS=");
    }

    private List<String> locations(Map<String, String> environment, String... arguments) {
        var application = new SpringApplication(Empty.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        KeycloakConfigApplication.addImageDefaults(application, environment);
        String[] allArguments = new String[arguments.length + 1];
        allArguments[0] = "--spring.config.additional-location=" + directory.toUri();
        System.arraycopy(arguments, 0, allArguments, 1, arguments.length);

        try (var context = application.run(allArguments)) {
            return Binder.get(context.getEnvironment())
                    .bind("import.files.locations", Bindable.listOf(String.class))
                    .orElse(List.of());
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Empty {
    }
}
