/*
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

package de.adorsys.keycloak.config.repository;

import de.adorsys.keycloak.config.condition.ConditionalOnKeycloakVersion26OrNewer;
import de.adorsys.keycloak.config.exception.ImportProcessingException;
import de.adorsys.keycloak.config.exception.KeycloakRepositoryException;
import de.adorsys.keycloak.config.model.OrganizationIdentityProviderLinkRepresentation;
import de.adorsys.keycloak.config.model.OrganizationIdentityProviderRepresentation;
import de.adorsys.keycloak.config.model.RoutedOrganizationDomainRepresentation;
import de.adorsys.keycloak.config.provider.KeycloakProvider;
import de.adorsys.keycloak.config.resource.OrganizationDomainsResource;
import de.adorsys.keycloak.config.resource.OrganizationIdentityProviderLinkResource;
import de.adorsys.keycloak.config.resource.OrganizationInvitationResource;
import de.adorsys.keycloak.config.util.ResponseUtil;
import org.keycloak.admin.client.CreatedResponseUtil;
import org.keycloak.admin.client.resource.OrganizationIdentityProviderResource;
import org.keycloak.admin.client.resource.OrganizationMemberResource;
import org.keycloak.admin.client.resource.OrganizationMembersResource;
import org.keycloak.admin.client.resource.OrganizationResource;
import org.keycloak.admin.client.resource.OrganizationsResource;
import org.keycloak.representations.idm.IdentityProviderRepresentation;
import org.keycloak.representations.idm.MemberRepresentation;
import org.keycloak.representations.idm.OrganizationRepresentation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;

@Service
@ConditionalOnProperty(prefix = "run", name = "operation", havingValue = "IMPORT", matchIfMissing = true)
@ConditionalOnKeycloakVersion26OrNewer
public class OrganizationRepository {

    private static final Logger logger = LoggerFactory.getLogger(OrganizationRepository.class);
    private static final int HTTP_CONFLICT = 409;

    private final RealmRepository realmRepository;
    private final KeycloakProvider keycloakProvider;

    public OrganizationRepository(RealmRepository realmRepository, KeycloakProvider keycloakProvider) {
        this.realmRepository = realmRepository;
        this.keycloakProvider = keycloakProvider;
    }

    public List<OrganizationRepresentation> getAll(String realmName) {
        return findAll(realmName, 100);
    }

    public Optional<OrganizationRepresentation> search(String realmName, String alias) {
        return getAll(realmName)
                .stream()
                .filter(o -> Objects.equals(alias, o.getAlias()))
                .findFirst();
    }

    /**
     * @return the organization; its domains are {@link RoutedOrganizationDomainRepresentation}s that carry the
     *     identity provider routing of Keycloak 26.8+, which the admin client's representation drops
     */
    public OrganizationRepresentation getByAlias(String realmName, String alias) {
        OrganizationRepresentation org = search(realmName, alias)
                .orElseThrow(() -> new NotFoundException("Organization with alias '" + alias + "' not found"));
        OrganizationRepresentation representation = getResourceById(realmName, org.getId()).toRepresentation();
        RoutedOrganizationDomainRepresentation.replaceDomains(representation, getDomains(realmName, org.getId()));
        return representation;
    }

    private List<RoutedOrganizationDomainRepresentation> getDomains(String realmName, String organizationId) {
        List<RoutedOrganizationDomainRepresentation> domains = keycloakProvider
                .getCustomApiProxy(OrganizationDomainsResource.class)
                .getOrganization(realmName, organizationId)
                .getDomains();
        return domains == null ? List.of() : domains;
    }

    public void create(String realmName, OrganizationRepresentation organization) {
        OrganizationsResource organizationsResource = getOrganizationsResource(realmName);
        try (Response response = organizationsResource.create(organization)) {
            String createdId = CreatedResponseUtil.getCreatedId(response);
            logger.debug("Created organization '{}' with id '{}'", organization.getAlias(), createdId);
        } catch (WebApplicationException error) {
            throw new ImportProcessingException(
                    String.format("Cannot create organization '%s' in realm '%s': %s",
                            organization.getAlias(), realmName, ResponseUtil.getErrorMessage(error)),
                    error
            );
        }
    }

    public void update(String realmName, OrganizationRepresentation organization) {
        OrganizationResource resource = getResourceById(realmName, organization.getId());
        try (Response response = resource.update(organization)) {
            requireSuccess(response, "update organization '%s' in realm '%s'", organization.getAlias(), realmName);
            logger.debug("Updated organization '{}'", organization.getAlias());
        }
    }

    public void delete(String realmName, OrganizationRepresentation organization) {
        OrganizationResource resource = getResourceById(realmName, organization.getId());
        try (Response response = resource.delete()) {
            requireSuccess(response, "delete organization '%s' in realm '%s'", organization.getAlias(), realmName);
            logger.debug("Deleted organization '{}'", organization.getAlias());
        }
    }

    public boolean hasInvitations(String realmName, String organizationId) {
        return !keycloakProvider.getCustomApiProxy(OrganizationInvitationResource.class)
                .searchInvitations(realmName, organizationId, null, 0, 1).isEmpty();
    }

    public List<IdentityProviderRepresentation> getIdentityProviders(String realmName, String organizationId) {
        return getResourceById(realmName, organizationId)
                .identityProviders()
                .getIdentityProviders();
    }

    public void addIdentityProvider(String realmName, String organizationId, String idpAlias) {
        OrganizationResource resource = getResourceById(realmName, organizationId);
        try (Response response = resource.identityProviders().addIdentityProvider(idpAlias)) {
            // 409: the identity provider is already linked, which is the desired state
            if (response.getStatus() != HTTP_CONFLICT) {
                requireSuccess(response, "link identity provider '%s' to organization '%s' in realm '%s'",
                        idpAlias, organizationId, realmName);
            }
            logger.debug("Added identity provider '{}' to organization '{}' (status={})", idpAlias, organizationId, response.getStatus());
        }
    }

    public OrganizationIdentityProviderLinkRepresentation getIdentityProviderLink(
            String realmName,
            String organizationId,
            String idpAlias
    ) {
        OrganizationIdentityProviderRepresentation identityProvider = keycloakProvider
                .getCustomApiProxy(OrganizationIdentityProviderLinkResource.class)
                .getIdentityProvider(realmName, organizationId, idpAlias);
        if (identityProvider.getOrganizationLinks() == null) return null;

        return identityProvider.getOrganizationLinks().stream()
                .filter(link -> Objects.equals(organizationId, link.getOrganizationId()))
                .findFirst()
                .orElse(null);
    }

    public void updateIdentityProviderLink(
            String realmName,
            String organizationId,
            String idpAlias,
            OrganizationIdentityProviderLinkRepresentation link
    ) {
        OrganizationIdentityProviderLinkResource resource = keycloakProvider
                .getCustomApiProxy(OrganizationIdentityProviderLinkResource.class);
        try (Response response = resource.updateIdentityProviderLink(
                realmName, organizationId, idpAlias, link)) {
            if (response.getStatusInfo().getFamily() != Response.Status.Family.SUCCESSFUL) {
                throw new KeycloakRepositoryException(
                        "Failed to update identity provider '%s' link for organization '%s' (status=%s)",
                        idpAlias,
                        organizationId,
                        response.getStatus());
            }
            logger.debug(
                    "Updated identity provider '{}' link for organization '{}' (status={})",
                    idpAlias,
                    organizationId,
                    response.getStatus());
        }
    }

    public void removeIdentityProvider(String realmName, String organizationId, String idpAlias) {
        OrganizationResource resource = getResourceById(realmName, organizationId);
        OrganizationIdentityProviderResource idpResource = resource.identityProviders().get(idpAlias);
        try (Response response = idpResource.delete()) {
            requireSuccess(response, "unlink identity provider '%s' from organization '%s' in realm '%s'",
                    idpAlias, organizationId, realmName);
            logger.debug("Removed identity provider '{}' from organization '{}' (status={})", idpAlias, organizationId, response.getStatus());
        }
    }

    public List<MemberRepresentation> getMembers(String realmName, String organizationId) {
        return findAllMembers(realmName, organizationId, 100);
    }

    public void addMember(String realmName, String organizationId, String userId) {
        OrganizationResource resource = getResourceById(realmName, organizationId);
        try (Response response = resource.members().addMember(userId)) {
            // 409: the user is already a member, which is the desired state
            if (response.getStatus() != HTTP_CONFLICT) {
                requireSuccess(response, "add user '%s' to organization '%s' in realm '%s'", userId, organizationId, realmName);
            }
            logger.debug("Added member '{}' to organization '{}' (status={})", userId, organizationId, response.getStatus());
        }
    }

    public void removeMember(String realmName, String organizationId, String userId) {
        OrganizationResource resource = getResourceById(realmName, organizationId);
        OrganizationMemberResource memberResource = resource.members().member(userId);
        try (Response response = memberResource.delete()) {
            requireSuccess(response, "remove user '%s' from organization '%s' in realm '%s'", userId, organizationId, realmName);
            logger.debug("Removed member '{}' from organization '{}' (status={})", userId, organizationId, response.getStatus());
        }
    }

    private List<OrganizationRepresentation> findAll(String realmName, int pageSize) {
        List<OrganizationRepresentation> allOrganizations = new ArrayList<>(pageSize);

        int loop = 0;
        var onePage = getOrganizationsResource(realmName).list(0, pageSize);
        while (onePage.size() == pageSize) {
            loop++;
            allOrganizations.addAll(onePage);
            onePage = getOrganizationsResource(realmName).list(pageSize * loop, pageSize);
        }
        allOrganizations.addAll(onePage);

        return allOrganizations;
    }

    // Keycloak returns only the first 10 members without first/max. search(null, null, first, max) is used because
    // list(first, max) does not exist in the 26.0.2 admin client.
    private List<MemberRepresentation> findAllMembers(String realmName, String organizationId, int pageSize) {
        OrganizationMembersResource membersResource = getResourceById(realmName, organizationId).members();
        List<MemberRepresentation> allMembers = new ArrayList<>(pageSize);

        int loop = 0;
        var onePage = membersResource.search(null, null, 0, pageSize);
        while (onePage.size() == pageSize) {
            loop++;
            allMembers.addAll(onePage);
            onePage = membersResource.search(null, null, pageSize * loop, pageSize);
        }
        allMembers.addAll(onePage);

        return allMembers;
    }

    // The admin client does not throw for methods that return a Response, so Keycloak's error answers are checked here
    private static void requireSuccess(Response response, String action, Object... args) {
        if (response.getStatusInfo().getFamily() == Response.Status.Family.SUCCESSFUL) return;

        String body;
        try {
            body = response.readEntity(String.class).trim();
        } catch (RuntimeException ignored) {
            body = "";
        }
        throw new ImportProcessingException("Cannot %s: HTTP %d %s", String.format(action, args), response.getStatus(), body);
    }

    private OrganizationsResource getOrganizationsResource(String realmName) {
        return realmRepository.getResource(realmName).organizations();
    }

    private OrganizationResource getResourceById(String realmName, String id) {
        return getOrganizationsResource(realmName).get(id);
    }
}
