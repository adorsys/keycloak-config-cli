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

import de.adorsys.keycloak.config.exception.InvalidImportException;
import de.adorsys.keycloak.config.model.OrganizationInvitationOperation;
import de.adorsys.keycloak.config.model.OrganizationInvitationRequest.ExpiredInvitationPolicy;
import de.adorsys.keycloak.config.properties.OrganizationInvitationProperties;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrganizationInvitationFileProviderTest {

    @TempDir
    private Path temporaryDirectory;

    @Test
    void shouldReadYamlWithSafeDefaultsAndCaseInsensitivePolicies() throws IOException {
        Path operationFile = write("""
                realm: invitation-operations
                organization: acme
                invitations:
                  - email: New.Member@Example.com
                    firstName: New
                    lastName: Member
                    existing: skip
                    expired: SkIp
                """);

        var operation = read(operationFile);

        assertThat(operation.realm(), is("invitation-operations"));
        assertThat(operation.organization(), is("acme"));
        assertThat(operation.invitations().get(0).email(), is("new.member@example.com"));
        assertThat(operation.invitations().get(0).effectiveExpiredPolicy(),
                is(ExpiredInvitationPolicy.SKIP));
    }

    @Test
    void shouldRejectMalformedEmailAfterValidRecipient() throws IOException {
        Path operationFile = write("""
                realm: invitation-operations
                organization: acme
                invitations:
                  - email: member+tag@example.test
                  - email: invalid-email
                """);

        InvalidImportException error = assertThrows(InvalidImportException.class, () -> read(operationFile));

        assertThat(error.getMessage(), containsString("invalid email format at invitation entry 2"));
    }

    @Test
    void shouldRejectDuplicateNormalizedEmails() throws IOException {
        Path operationFile = write("""
                realm: invitation-operations
                organization: acme
                invitations:
                  - email: member@example.com
                  - email: " MEMBER@example.com "
                """);

        InvalidImportException error = assertThrows(
                InvalidImportException.class,
                () -> read(operationFile));

        assertThat(error.getMessage(), containsString("duplicate invitation email 'member@example.com'"));
    }

    @Test
    void shouldRejectUnknownFields() throws IOException {
        Path operationFile = write("""
                realm: invitation-operations
                organization: acme
                unexpected: true
                invitations:
                  - email: member@example.com
                """);

        InvalidImportException error = assertThrows(
                InvalidImportException.class,
                () -> read(operationFile));

        assertThat(error.getMessage(), containsString("Unrecognized field \"unexpected\""));
    }

    private OrganizationInvitationOperation read(Path operationFile) {
        try (var validator = new LocalValidatorFactoryBean()) {
            validator.setMessageInterpolator(new ParameterMessageInterpolator());
            validator.afterPropertiesSet();
            return new OrganizationInvitationFileProvider(
                    new OrganizationInvitationProperties(operationFile.toString()),
                    new PathMatchingResourcePatternResolver(),
                    validator).read();
        }
    }

    private Path write(String content) throws IOException {
        return Files.writeString(temporaryDirectory.resolve("organization-invitations.yaml"), content);
    }
}
