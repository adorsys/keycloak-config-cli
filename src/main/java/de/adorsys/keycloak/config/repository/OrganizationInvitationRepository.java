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

package de.adorsys.keycloak.config.repository;

import de.adorsys.keycloak.config.exception.KeycloakRepositoryException;
import de.adorsys.keycloak.config.model.OrganizationInvitationMemberRepresentation;
import de.adorsys.keycloak.config.model.OrganizationInvitationOrganizationRepresentation;
import de.adorsys.keycloak.config.model.OrganizationInvitationRepresentation;
import de.adorsys.keycloak.config.provider.KeycloakProvider;
import de.adorsys.keycloak.config.resource.OrganizationInvitationResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

import jakarta.ws.rs.core.Response;

@Service
@ConditionalOnExpression("'${run.operation:IMPORT}' == 'IMPORT' || "
        + "'${run.operation:IMPORT}' == 'ORGANIZATION_INVITATIONS'")
public class OrganizationInvitationRepository {

    private static final int ORGANIZATION_PAGE_SIZE = 100;

    private final KeycloakProvider keycloakProvider;

    public OrganizationInvitationRepository(KeycloakProvider keycloakProvider) {
        this.keycloakProvider = keycloakProvider;
    }

    public String getKeycloakVersion() {
        return keycloakProvider.getKeycloakVersion();
    }

    public boolean organizationsEnabled(String realm) {
        return Boolean.TRUE.equals(invitationResource().getRealm(realm)
                .isOrganizationsEnabled());
    }

    public OrganizationInvitationOrganizationRepresentation getOrganization(String realm, String alias) {
        int first = 0;
        while (true) {
            List<OrganizationInvitationOrganizationRepresentation> organizations =
                    invitationResource().searchOrganizations(
                            realm, null, false, first, ORGANIZATION_PAGE_SIZE);
            OrganizationInvitationOrganizationRepresentation matchingOrganization = organizations.stream()
                    .filter(organization -> alias.equals(organization.getAlias()))
                    .findFirst()
                    .orElse(null);
            if (matchingOrganization != null) {
                return matchingOrganization;
            }
            if (organizations.size() < ORGANIZATION_PAGE_SIZE) {
                throw new KeycloakRepositoryException(
                        "Organization with alias '%s' not found in realm '%s'", alias, realm);
            }
            first += organizations.size();
        }
    }

    public void validateClient(String realm, String clientId) {
        ClientRepresentation client = keycloakProvider.getInstance()
                .realm(realm)
                .clients()
                .findByClientId(clientId)
                .stream()
                .findFirst()
                .orElseThrow(() -> new KeycloakRepositoryException(
                        "Client '%s' not found in realm '%s'", clientId, realm));
        if (!Boolean.TRUE.equals(client.isEnabled())) {
            throw new KeycloakRepositoryException(
                    "Client '%s' is disabled in realm '%s'", clientId, realm);
        }
    }

    public boolean isMember(String realm, String organizationId, String email) {
        String normalizedEmail = normalizeEmail(email);
        return invitationResource().searchMembers(
                        realm, organizationId, normalizedEmail, true, 0, 2)
                .stream()
                .map(OrganizationInvitationMemberRepresentation::getEmail)
                .filter(memberEmail -> memberEmail != null)
                .map(OrganizationInvitationRepository::normalizeEmail)
                .anyMatch(normalizedEmail::equals);
    }

    public OrganizationInvitationRepresentation findInvitation(
            String realm,
            String organizationId,
            String email
    ) {
        String normalizedEmail = normalizeEmail(email);
        return invitationResource().searchInvitations(
                        realm, organizationId, normalizedEmail, 0, 2)
                .stream()
                .filter(invitation -> normalizedEmail.equals(normalizeEmail(invitation.getEmail())))
                .findFirst()
                .orElse(null);
    }

    public boolean hasInvitations(String realmName, String organizationId) {
        return !invitationResource().searchInvitations(realmName, organizationId, null, 0, 1).isEmpty();
    }

    public void invite(
            String realm,
            String organizationId,
            String email,
            String firstName,
            String lastName,
            String clientId
    ) {
        try (Response response = invitationResource().inviteUser(
                realm,
                organizationId,
                email,
                firstName,
                lastName,
                clientId)) {
            if (response.getStatusInfo().getFamily() != Response.Status.Family.SUCCESSFUL) {
                String body = readBody(response);
                throw new KeycloakRepositoryException(
                        "Unable to invite '%s' to organization '%s' (status=%s%s)",
                        email,
                        organizationId,
                        response.getStatus(),
                        body.isBlank() ? "" : ", response=" + body);
            }
        }
    }

    private OrganizationInvitationResource invitationResource() {
        return keycloakProvider.getCustomApiProxy(OrganizationInvitationResource.class);
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String readBody(Response response) {
        try {
            return response.hasEntity() ? response.readEntity(String.class).trim() : "";
        } catch (RuntimeException ignored) {
            return "";
        }
    }
}
