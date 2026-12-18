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

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import de.adorsys.keycloak.config.exception.InvalidImportException;
import de.adorsys.keycloak.config.model.OrganizationInvitationOperation;
import de.adorsys.keycloak.config.model.OrganizationInvitationRequest;
import de.adorsys.keycloak.config.properties.OrganizationInvitationProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

import jakarta.validation.Validator;

@Component
@ConditionalOnProperty(prefix = "run", name = "operation", havingValue = "ORGANIZATION_INVITATIONS")
public class OrganizationInvitationFileProvider {

    private static final JsonMapper OBJECT_MAPPER = JsonMapper.builder(new YAMLFactory())
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
            .build();

    private final OrganizationInvitationProperties properties;
    private final PathMatchingResourcePatternResolver patternResolver;
    private final Validator validator;

    public OrganizationInvitationFileProvider(
            OrganizationInvitationProperties properties,
            PathMatchingResourcePatternResolver patternResolver,
            Validator validator
    ) {
        this.properties = properties;
        this.patternResolver = patternResolver;
        this.validator = validator;
    }

    public OrganizationInvitationOperation read() {
        String location = prepareResourceLocation(properties.getFile());
        Resource resource = patternResolver.getResource(location);

        try (var inputStream = resource.getInputStream()) {
            OrganizationInvitationOperation operation = OBJECT_MAPPER.readValue(
                    inputStream,
                    OrganizationInvitationOperation.class);
            validate(operation);
            return operation;
        } catch (IOException | IllegalArgumentException error) {
            throw new InvalidImportException(
                    "Unable to read organization invitation operation '" + properties.getFile()
                            + "': " + error.getMessage(),
                    error);
        }
    }

    private static String prepareResourceLocation(String location) {
        return location.contains(":") ? location : "file:" + location;
    }

    private void validate(OrganizationInvitationOperation operation) {
        if (operation == null) {
            throw new IllegalArgumentException("operation must not be empty");
        }
        if (isBlank(operation.realm())) {
            throw new IllegalArgumentException("realm must not be blank");
        }
        if (isBlank(operation.organization())) {
            throw new IllegalArgumentException("organization alias must not be blank");
        }
        if (operation.invitations() == null || operation.invitations().isEmpty()) {
            throw new IllegalArgumentException("invitations must not be empty");
        }

        Set<String> emails = new HashSet<>();
        for (int index = 0; index < operation.invitations().size(); index++) {
            OrganizationInvitationRequest invitation = operation.invitations().get(index);
            if (invitation == null || isBlank(invitation.email())) {
                throw new IllegalArgumentException("invitation email must not be blank at entry " + (index + 1));
            }
            if (!validator.validateProperty(invitation, "email").isEmpty()) {
                throw new IllegalArgumentException("invalid email format at invitation entry " + (index + 1));
            }
            if (!emails.add(invitation.email())) {
                throw new IllegalArgumentException(
                        "duplicate invitation email '" + invitation.email() + "'");
            }
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
