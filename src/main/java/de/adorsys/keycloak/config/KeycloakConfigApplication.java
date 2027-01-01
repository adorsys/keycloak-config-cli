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

import de.adorsys.keycloak.config.properties.RunConfigProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Binder;

import java.util.Arrays;
import java.util.Map;

@SpringBootApplication(proxyBeanMethods = false)
@EnableConfigurationProperties(RunConfigProperties.class)
public class KeycloakConfigApplication {
    public static void main(String[] args) {
        // https://docs.spring.io/spring-boot/docs/current/reference/htmlsingle/#boot-features-application-exit
        var application = new SpringApplication(KeycloakConfigApplication.class);
        application.addInitializers(context -> {
            Binder configuration = Binder.get(context.getEnvironment());
            boolean dryRun = Boolean.TRUE.equals(configuration.bind("import.dry-run", Boolean.class).orElse(false));
            var operation = configuration.bind("run.operation", RunConfigProperties.Operation.class)
                    .orElse(RunConfigProperties.Operation.IMPORT);
            if (dryRun && operation != RunConfigProperties.Operation.IMPORT) {
                throw new IllegalArgumentException("Dry-run is only available for realm imports");
            }
        });
        addImageDefaults(application, System.getenv());
        String[] arguments = Arrays.stream(args)
                .map(KeycloakConfigApplication::normalizeDryRunFlag)
                .toArray(String[]::new);
        Runtime.getRuntime().exit(SpringApplication.exit(application.run(arguments)));
    }

    /**
     * The container image sets DEFAULT_IMPORT_FILES_LOCATIONS. It is applied as a default property, so that
     * import.files.locations from a config file, an environment variable or the command line replaces it.
     */
    static void addImageDefaults(SpringApplication application, Map<String, String> environment) {
        String locations = environment.get("DEFAULT_IMPORT_FILES_LOCATIONS");
        if (locations != null && !locations.isBlank()) {
            application.setDefaultProperties(Map.of("import.files.locations", locations));
        }
    }

    private static String normalizeDryRunFlag(String argument) {
        return switch (argument) {
            case "--dry-run", "--dry-run=", "--import.dry-run", "--import.dry-run=" -> "--import.dry-run=true";
            default -> argument.startsWith("--dry-run=") ? "--import." + argument.substring(2) : argument;
        };
    }
}
