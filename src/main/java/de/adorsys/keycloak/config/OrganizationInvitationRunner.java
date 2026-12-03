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

package de.adorsys.keycloak.config;

import de.adorsys.keycloak.config.properties.KeycloakConfigProperties;
import de.adorsys.keycloak.config.properties.OrganizationInvitationProperties;
import de.adorsys.keycloak.config.provider.OrganizationInvitationFileProvider;
import de.adorsys.keycloak.config.service.OrganizationInvitationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "run", name = "operation", havingValue = "ORGANIZATION_INVITATIONS")
@EnableConfigurationProperties({OrganizationInvitationProperties.class, KeycloakConfigProperties.class})
public class OrganizationInvitationRunner implements CommandLineRunner, ExitCodeGenerator {

    private static final Logger logger = LoggerFactory.getLogger(OrganizationInvitationRunner.class);

    private final OrganizationInvitationFileProvider fileProvider;
    private final OrganizationInvitationService invitationService;
    private int exitCode;

    public OrganizationInvitationRunner(
            OrganizationInvitationFileProvider fileProvider,
            OrganizationInvitationService invitationService
    ) {
        this.fileProvider = fileProvider;
        this.invitationService = invitationService;
    }

    @Override
    public void run(String... args) {
        try {
            OrganizationInvitationService.Result result = invitationService.execute(fileProvider.read());
            logger.info(
                    "Organization invitation operation completed: {} created, {} skipped",
                    result.created(),
                    result.skipped());
        } catch (Exception error) {
            logger.error("Organization invitation operation failed: {}", error.getMessage(), error);
            exitCode = 1;
            if (logger.isDebugEnabled()) {
                throw error;
            }
        }
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
