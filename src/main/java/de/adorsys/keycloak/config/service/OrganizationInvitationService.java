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

import de.adorsys.keycloak.config.exception.KeycloakRepositoryException;
import de.adorsys.keycloak.config.model.OrganizationInvitationOperation;
import de.adorsys.keycloak.config.model.OrganizationInvitationOrganizationRepresentation;
import de.adorsys.keycloak.config.model.OrganizationInvitationRepresentation;
import de.adorsys.keycloak.config.model.OrganizationInvitationRequest;
import de.adorsys.keycloak.config.repository.OrganizationInvitationRepository;
import de.adorsys.keycloak.config.util.VersionUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.Locale;

import static de.adorsys.keycloak.config.model.OrganizationInvitationRepresentation.Status.EXPIRED;
import static de.adorsys.keycloak.config.model.OrganizationInvitationRequest.ExistingInvitationPolicy.SKIP;

@Service
@ConditionalOnProperty(prefix = "run", name = "operation", havingValue = "ORGANIZATION_INVITATIONS")
public class OrganizationInvitationService {

    private static final Logger logger = LoggerFactory.getLogger(OrganizationInvitationService.class);
    private static final String MINIMUM_VERSION = "26.5.0";
    private static final String CLIENT_SELECTION_MINIMUM_VERSION = "26.8.0";

    private final OrganizationInvitationRepository repository;
    private final OrganizationInvitationLock invitationLock;

    public OrganizationInvitationService(
            OrganizationInvitationRepository repository,
            OrganizationInvitationLock invitationLock
    ) {
        this.repository = repository;
        this.invitationLock = invitationLock;
    }

    public Result execute(OrganizationInvitationOperation operation) {
        String keycloakVersion = verifyCompatibility();

        String realm = operation.realm();
        if (!repository.organizationsEnabled(realm)) {
            throw new KeycloakRepositoryException(
                    "Organizations are disabled in realm '%s'", realm);
        }

        OrganizationInvitationOrganizationRepresentation organization = repository.getOrganization(
                realm,
                operation.organization());
        return invitationLock.withLock(
                organization.getId(), () -> sendInvitations(realm, operation, organization, keycloakVersion));
    }

    private Result sendInvitations(
            String realm,
            OrganizationInvitationOperation operation,
            OrganizationInvitationOrganizationRepresentation organization,
            String keycloakVersion
    ) {
        if (!organization.isEnabled()) {
            throw new KeycloakRepositoryException(
                    "Organization '%s' is disabled in realm '%s'",
                    operation.organization(),
                    realm);
        }

        int created = 0;
        int skipped = 0;
        for (OrganizationInvitationRequest invitation : operation.invitations()) {
            validateClient(realm, invitation.clientId(), keycloakVersion);
            Outcome outcome = executeInvitation(realm, organization, invitation);
            if (outcome == Outcome.CREATED) {
                created++;
            } else {
                skipped++;
            }
        }
        return new Result(created, skipped);
    }

    private void validateClient(String realm, String clientId, String keycloakVersion) {
        if (clientId == null || clientId.isBlank()) {
            return;
        }
        repository.validateClient(realm, clientId);
        if (VersionUtil.lt(keycloakVersion, CLIENT_SELECTION_MINIMUM_VERSION)) {
            throw new KeycloakRepositoryException(
                    "Selecting an invitation client requires Keycloak %s or newer, but server is %s; "
                            + "omit clientId to use Keycloak's default account client",
                    CLIENT_SELECTION_MINIMUM_VERSION,
                    keycloakVersion);
        }
    }

    private Outcome executeInvitation(
            String realm,
            OrganizationInvitationOrganizationRepresentation organization,
            OrganizationInvitationRequest invitation
    ) {
        String email = normalizeEmail(invitation.email());
        if (repository.isMember(realm, organization.getId(), email)) {
            logger.info(
                    "Skipping invitation for '{}': already a member of organization '{}'",
                    email,
                    organization.getAlias());
            return Outcome.SKIPPED;
        }

        OrganizationInvitationRepresentation existing = repository.findInvitation(
                realm,
                organization.getId(),
                email);
        if (existing != null) {
            if (existing.getStatus() != EXPIRED
                    && invitation.effectiveExistingPolicy() == SKIP) {
                logger.info(
                        "Skipping invitation for '{}': a pending invitation already exists in organization '{}'",
                        email,
                        organization.getAlias());
                return Outcome.SKIPPED;
            }
            logger.info(
                    "Skipping invitation for '{}': an expired invitation exists in organization '{}'",
                    email,
                    organization.getAlias());
            return Outcome.SKIPPED;
        }

        repository.invite(
                realm,
                organization.getId(),
                email,
                invitation.firstName(),
                invitation.lastName(),
                invitation.clientId());
        logger.info("Created invitation for '{}' in organization '{}'", email, organization.getAlias());
        return Outcome.CREATED;
    }

    private String verifyCompatibility() {
        String version = repository.getKeycloakVersion();
        if (version == null || version.isBlank() || "unknown".equals(version)) {
            throw new KeycloakRepositoryException(
                    "Organization invitations require a known Keycloak version of %s or newer",
                    MINIMUM_VERSION);
        }
        if (VersionUtil.lt(version, MINIMUM_VERSION)) {
            throw new KeycloakRepositoryException(
                    "Organization invitations require Keycloak %s or newer, but server is %s",
                    MINIMUM_VERSION,
                    version);
        }
        return version;
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private enum Outcome {
        CREATED, SKIPPED
    }

    public record Result(int created, int skipped) {
    }
}
