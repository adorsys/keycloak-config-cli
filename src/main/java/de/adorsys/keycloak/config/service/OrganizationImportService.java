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

package de.adorsys.keycloak.config.service;

import de.adorsys.keycloak.config.condition.ConditionalOnKeycloakVersion26OrNewer;
import de.adorsys.keycloak.config.exception.ImportProcessingException;
import de.adorsys.keycloak.config.model.OrganizationIdentityProviderLinkRepresentation;
import de.adorsys.keycloak.config.model.RealmImport;
import de.adorsys.keycloak.config.model.RoutedOrganizationDomainRepresentation;
import de.adorsys.keycloak.config.properties.ImportConfigProperties;
import de.adorsys.keycloak.config.provider.KeycloakProvider;
import de.adorsys.keycloak.config.repository.OrganizationRepository;
import de.adorsys.keycloak.config.repository.UserRepository;
import de.adorsys.keycloak.config.util.CloneUtil;
import de.adorsys.keycloak.config.util.VersionUtil;
import org.keycloak.representations.idm.IdentityProviderRepresentation;
import org.keycloak.representations.idm.MemberRepresentation;
import org.keycloak.representations.idm.OrganizationDomainRepresentation;
import org.keycloak.representations.idm.OrganizationRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static de.adorsys.keycloak.config.properties.ImportConfigProperties.ImportManagedProperties.ImportManagedPropertiesValues;

@Service
@ConditionalOnProperty(prefix = "run", name = "operation", havingValue = "IMPORT", matchIfMissing = true)
@ConditionalOnKeycloakVersion26OrNewer
public class OrganizationImportService {

    private static final Logger logger = LoggerFactory.getLogger(OrganizationImportService.class);

    private static final String DOMAINS = "domains";
    private static final String IDENTITY_PROVIDERS = "identityProviders";
    private static final String AUTO_MEMBERSHIP = "autoMembership";
    private static final String MEMBERSHIP_TYPE = "membershipType";
    private static final String IDP_LINK_SETTINGS_MIN_VERSION = "26.8";
    private static final String FROM_ORGANIZATION = "' from organization '";

    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final ImportConfigProperties importConfigProperties;
    private final KeycloakProvider keycloakProvider;

    public OrganizationImportService(
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            ImportConfigProperties importConfigProperties,
            KeycloakProvider keycloakProvider
    ) {
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.importConfigProperties = importConfigProperties;
        this.keycloakProvider = keycloakProvider;
    }

    public void doImport(RealmImport realmImport) {
        List<OrganizationImport> organizations = getOrganizations(realmImport);
        if (organizations == null || organizations.isEmpty()) return;

        String realmName = realmImport.getRealm();
        Failures failures = new Failures(realmName);

        try {
            createOrUpdateOrDeleteOrganizations(realmName, organizations, failures);
        } catch (RuntimeException e) {
            failures.add("Failed to import organizations", e);
        }

        if (!failures.isEmpty() && importConfigProperties.getBehaviors().isFailOnOrganizationError()) {
            throw new ImportProcessingException(
                    "Organization import for realm '%s' failed with %d error(s): %s",
                    realmName, failures.size(), String.join("; ", failures.messages()));
        }
    }

    private List<OrganizationImport> getOrganizations(RealmImport realmImport) {
        List<Map<String, Object>> raw = realmImport.getOrganizationsRaw();
        if (raw == null) return null;

        return raw.stream()
                .map(r -> new OrganizationImport(
                        toOrganizationRepresentation(r),
                        getDeclaredDomains(r),
                        getDeclaredIdentityProviderLinks(r)))
                .toList();
    }

    /**
     * Link settings are project-level import fields rather than properties of Keycloak's
     * {@link IdentityProviderRepresentation}. Remove them before converting the organization while preserving all
     * existing identity-provider properties.
     */
    private static OrganizationRepresentation toOrganizationRepresentation(Map<String, Object> rawOrganization) {
        Map<String, Object> sanitized = new LinkedHashMap<>(rawOrganization);
        if (rawOrganization.get(IDENTITY_PROVIDERS) instanceof Collection<?> rawIdentityProviders) {
            sanitized.put(IDENTITY_PROVIDERS, rawIdentityProviders.stream()
                    .map(OrganizationImportService::withoutIdentityProviderLinkSettings)
                    .toList());
        }
        return CloneUtil.deepClone(sanitized, OrganizationRepresentation.class);
    }

    private static Object withoutIdentityProviderLinkSettings(Object rawIdentityProvider) {
        if (!(rawIdentityProvider instanceof Map<?, ?> rawMap)) return rawIdentityProvider;

        Map<Object, Object> sanitized = new LinkedHashMap<>(rawMap);
        sanitized.remove(AUTO_MEMBERSHIP);
        sanitized.remove(MEMBERSHIP_TYPE);
        return sanitized;
    }

    private static List<DeclaredIdentityProviderLink> getDeclaredIdentityProviderLinks(
            Map<String, Object> rawOrganization
    ) {
        if (!(rawOrganization.get(IDENTITY_PROVIDERS) instanceof Collection<?> rawIdentityProviders)) {
            return List.of();
        }

        return rawIdentityProviders.stream()
                .filter(Map.class::isInstance)
                .map(Map.class::cast)
                .filter(raw -> raw.get("alias") != null)
                .map(raw -> new DeclaredIdentityProviderLink(
                        String.valueOf(raw.get("alias")),
                        raw.containsKey(AUTO_MEMBERSHIP)
                                ? toBoolean(raw.get(AUTO_MEMBERSHIP)).orElse(null)
                                : null,
                        raw.containsKey(MEMBERSHIP_TYPE)
                                ? Objects.toString(raw.get(MEMBERSHIP_TYPE), null)
                                : null))
                .toList();
    }

    /**
     * Reads the domains from the raw import, because the admin client's {@link OrganizationDomainRepresentation}
     * drops the identity provider routing and cannot tell a missing {@code verified} from {@code false}.
     */
    private static List<DeclaredDomain> getDeclaredDomains(Map<String, Object> rawOrganization) {
        if (!(rawOrganization.get(DOMAINS) instanceof Collection<?> rawDomains)) return List.of();

        return rawDomains.stream()
                .filter(Map.class::isInstance)
                .map(Map.class::cast)
                .filter(rawDomain -> rawDomain.get("name") != null)
                .map(rawDomain -> new DeclaredDomain(
                        String.valueOf(rawDomain.get("name")),
                        toBoolean(rawDomain.get("verified")).orElse(null),
                        // a declared null or empty alias removes the routing, a missing one keeps it
                        rawDomain.containsKey("identityProviderAlias")
                                ? Objects.toString(rawDomain.get("identityProviderAlias"), "")
                                : null,
                        toBoolean(rawDomain.get("autoRedirect")).orElse(null)))
                .toList();
    }

    private static Optional<Boolean> toBoolean(Object value) {
        if (value == null) return Optional.empty();
        if (value instanceof Boolean bool) return Optional.of(bool);
        return Optional.of(Boolean.parseBoolean(value.toString()));
    }

    private void createOrUpdateOrDeleteOrganizations(
            String realmName,
            List<OrganizationImport> organizations,
            Failures failures
    ) {
        List<OrganizationRepresentation> existingOrganizations = organizationRepository.getAll(realmName);

        if (importConfigProperties.getManaged().getOrganization() == ImportManagedPropertiesValues.FULL) {
            deleteOrganizationsMissingInImport(realmName, organizations, existingOrganizations, failures);
        }

        Set<String> seenAliases = new HashSet<>();
        for (OrganizationImport organization : organizations) {
            String alias = organization.organization().getAlias();
            if (alias == null || alias.isBlank()) {
                failures.add("Organization '" + organization.organization().getName() + "' has no alias", null);
                continue;
            }
            if (!seenAliases.add(alias)) {
                failures.add("Organization alias '" + alias + "' is declared more than once", null);
                continue;
            }

            try {
                createOrUpdateOrganization(realmName, organization, failures);
            } catch (RuntimeException e) {
                failures.add("Failed to import organization '" + alias + "'", e);
            }
        }
    }

    private void deleteOrganizationsMissingInImport(
            String realmName,
            List<OrganizationImport> organizations,
            List<OrganizationRepresentation> existingOrganizations,
            Failures failures
    ) {
        for (OrganizationRepresentation existingOrganization : existingOrganizations) {
            if (!hasOrganizationWithAlias(organizations, existingOrganization.getAlias())) {
                logger.debug("Delete organization '{}' in realm '{}'", existingOrganization.getAlias(), realmName);
                try {
                    organizationRepository.delete(realmName, existingOrganization);
                } catch (RuntimeException e) {
                    failures.add("Failed to delete organization '" + existingOrganization.getAlias() + "'", e);
                }
            }
        }
    }

    /**
     * Keycloak 26.8+ only accepts a domain routed to an identity provider that is linked to the organization.
     * Therefore, identity providers are linked before the organization (and its domain routing) is updated, and
     * unlinked afterwards. A new organization is created without domain routing, which the update then sets.
     */
    private void createOrUpdateOrganization(String realmName, OrganizationImport organizationImport, Failures failures) {
        OrganizationRepresentation organization = organizationImport.organization();
        String organizationAlias = organization.getAlias();

        OrganizationRepresentation existingOrganization;
        if (organizationRepository.search(realmName, organizationAlias).isPresent()) {
            existingOrganization = organizationRepository.getByAlias(realmName, organizationAlias);
        } else {
            logger.debug("Create organization '{}' in realm '{}'", organizationAlias, realmName);
            organizationRepository.create(realmName, withoutDomainRouting(organizationImport));
            existingOrganization = organizationRepository.getByAlias(realmName, organizationAlias);
        }

        String organizationId = existingOrganization.getId();
        addIdentityProviderAssociations(realmName, organizationId, organization, failures);
        updateIdentityProviderLinkSettings(realmName, organizationId, organizationImport);
        updateOrganizationIfNecessary(realmName, organizationImport, existingOrganization);
        removeIdentityProviderAssociations(realmName, organizationId, organization, failures);
        manageMemberships(realmName, organizationId, organization, failures);
    }

    private static OrganizationRepresentation withoutDomainRouting(OrganizationImport organizationImport) {
        // deepClone only returns null for a null input; imported organizations are never null
        OrganizationRepresentation organization = Objects.requireNonNull(
                CloneUtil.deepClone(organizationImport.organization()),
                "organization to create");
        RoutedOrganizationDomainRepresentation.replaceDomains(organization, organizationImport.domains().stream()
                .map(declared -> mergeDomain(declared, null).withoutRouting())
                .toList());
        return organization;
    }

    private void updateOrganizationIfNecessary(
            String realmName,
            OrganizationImport organizationImport,
            OrganizationRepresentation existingOrganization
    ) {
        OrganizationRepresentation patched = Objects.requireNonNull(
                CloneUtil.patch(existingOrganization, organizationImport.organization(), "id", DOMAINS),
                "patched organization");
        patched.setId(existingOrganization.getId());

        Collection<RoutedOrganizationDomainRepresentation> domains =
                mergeDomains(existingOrganization.getDomains(), organizationImport.domains());
        RoutedOrganizationDomainRepresentation.replaceDomains(patched, domains);

        if (CloneUtil.deepEquals(existingOrganization, patched, DOMAINS)
                && sameDomains(existingOrganization.getDomains(), domains)) {
            logger.debug("No need to update organization '{}' in realm '{}'", existingOrganization.getAlias(), realmName);
        } else {
            logger.debug("Update organization '{}' in realm '{}'", existingOrganization.getAlias(), realmName);
            organizationRepository.update(realmName, patched);
        }
    }

    /**
     * Existing domains are kept; declared domains are added or updated. Properties a declared domain does not
     * specify keep their current value, so domain routing set outside the import (e.g. by the Keycloak 26.8
     * migration) is not erased.
     */
    private static Collection<RoutedOrganizationDomainRepresentation> mergeDomains(
            Set<OrganizationDomainRepresentation> existingDomains,
            List<DeclaredDomain> declaredDomains
    ) {
        Map<String, RoutedOrganizationDomainRepresentation> merged = new LinkedHashMap<>();
        if (existingDomains != null) {
            existingDomains.forEach(domain -> merged.put(domain.getName(), RoutedOrganizationDomainRepresentation.of(domain)));
        }
        for (DeclaredDomain declared : declaredDomains) {
            merged.put(declared.name(), mergeDomain(declared, merged.get(declared.name())));
        }
        return merged.values();
    }

    private static RoutedOrganizationDomainRepresentation mergeDomain(
            DeclaredDomain declared,
            RoutedOrganizationDomainRepresentation current
    ) {
        RoutedOrganizationDomainRepresentation domain = new RoutedOrganizationDomainRepresentation(declared.name());
        domain.setVerified(declared.verified() != null ? declared.verified() : current != null && current.isVerified());

        if ("".equals(declared.identityProviderAlias())) {
            // routing explicitly removed: without an identity provider there is nothing to redirect to
            domain.setIdentityProviderAlias(null);
            domain.setAutoRedirect(Boolean.FALSE);
            return domain;
        }

        String currentAlias = current != null ? current.getIdentityProviderAlias() : null;
        Boolean currentAutoRedirect = current != null ? current.getAutoRedirect() : null;
        domain.setIdentityProviderAlias(declared.identityProviderAlias() != null ? declared.identityProviderAlias() : currentAlias);
        domain.setAutoRedirect(declared.autoRedirect() != null ? declared.autoRedirect() : currentAutoRedirect);
        return domain;
    }

    private static boolean sameDomains(
            Set<OrganizationDomainRepresentation> existingDomains,
            Collection<RoutedOrganizationDomainRepresentation> domains
    ) {
        return Objects.equals(domainState(existingDomains), domainState(domains));
    }

    private static Map<String, List<Object>> domainState(Collection<? extends OrganizationDomainRepresentation> domains) {
        if (domains == null) return Map.of();
        return domains.stream()
                .map(RoutedOrganizationDomainRepresentation::of)
                .collect(Collectors.toMap(
                        OrganizationDomainRepresentation::getName,
                        domain -> Arrays.asList(
                                domain.isVerified(),
                                domain.getIdentityProviderAlias(),
                                Boolean.TRUE.equals(domain.getAutoRedirect()))));
    }

    private boolean hasOrganizationWithAlias(List<OrganizationImport> organizations, String alias) {
        return organizations.stream().anyMatch(org -> Objects.equals(org.organization().getAlias(), alias));
    }

    private void addIdentityProviderAssociations(
            String realmName,
            String orgId,
            OrganizationRepresentation organization,
            Failures failures
    ) {
        Set<String> configuredAliases = getConfiguredIdentityProviderAliases(organization);
        if (configuredAliases.isEmpty()) return;

        Set<String> existingAliases = getExistingIdentityProviderAliases(realmName, orgId);
        for (String idpAlias : configuredAliases) {
            if (!existingAliases.contains(idpAlias)) {
                try {
                    organizationRepository.addIdentityProvider(realmName, orgId, idpAlias);
                } catch (RuntimeException e) {
                    failures.add("Failed to associate identity provider '" + idpAlias
                            + "' with organization '" + organization.getAlias() + "'", e);
                }
            }
        }
    }

    private void removeIdentityProviderAssociations(
            String realmName,
            String orgId,
            OrganizationRepresentation organization,
            Failures failures
    ) {
        if (importConfigProperties.getManaged().getOrganization() != ImportManagedPropertiesValues.FULL) return;

        Set<String> configuredAliases = getConfiguredIdentityProviderAliases(organization);
        for (String existingAlias : getExistingIdentityProviderAliases(realmName, orgId)) {
            if (!configuredAliases.contains(existingAlias)) {
                try {
                    organizationRepository.removeIdentityProvider(realmName, orgId, existingAlias);
                } catch (RuntimeException e) {
                    failures.add("Failed to remove identity provider '" + existingAlias
                            + FROM_ORGANIZATION + organization.getAlias() + "'", e);
                }
            }
        }
    }

    private void updateIdentityProviderLinkSettings(
            String realmName,
            String organizationId,
            OrganizationImport organizationImport
    ) {
        List<DeclaredIdentityProviderLink> configuredLinks = organizationImport.identityProviderLinks().stream()
                .filter(DeclaredIdentityProviderLink::hasSettings)
                .toList();
        if (configuredLinks.isEmpty()) return;

        String keycloakVersion = keycloakProvider.getKeycloakVersion();
        if (!VersionUtil.ge(keycloakVersion, IDP_LINK_SETTINGS_MIN_VERSION)) {
            logger.warn(
                    "Ignoring identity-provider link settings for organization '{}' in realm '{}': "
                            + "autoMembership and membershipType require Keycloak {} or newer, but the server is {}",
                    organizationImport.organization().getAlias(),
                    realmName,
                    IDP_LINK_SETTINGS_MIN_VERSION,
                    keycloakVersion);
            return;
        }

        for (DeclaredIdentityProviderLink configured : configuredLinks) {
            OrganizationIdentityProviderLinkRepresentation current = organizationRepository.getIdentityProviderLink(
                    realmName, organizationId, configured.alias());
            if (current == null) current = defaultIdentityProviderLink(organizationId);

            Boolean desiredAutoMembership = configured.autoMembership() != null
                    ? configured.autoMembership()
                    : current.getAutoMembership();
            String desiredMembershipType = configured.membershipType() != null
                    ? configured.membershipType()
                    : current.getMembershipType();

            if (Objects.equals(current.getAutoMembership(), desiredAutoMembership)
                    && Objects.equals(current.getMembershipType(), desiredMembershipType)) {
                logger.debug(
                        "No need to update identity provider '{}' link for organization '{}' in realm '{}'",
                        configured.alias(),
                        organizationImport.organization().getAlias(),
                        realmName);
                continue;
            }

            OrganizationIdentityProviderLinkRepresentation desired =
                    new OrganizationIdentityProviderLinkRepresentation(organizationId);
            desired.setAutoMembership(desiredAutoMembership);
            desired.setMembershipType(desiredMembershipType);
            organizationRepository.updateIdentityProviderLink(
                    realmName, organizationId, configured.alias(), desired);
        }
    }

    private static OrganizationIdentityProviderLinkRepresentation defaultIdentityProviderLink(String organizationId) {
        // Keycloak creates new links with these defaults. A missing representation is treated the same way so
        // imports remain compatible with a server response that omits link metadata.
        OrganizationIdentityProviderLinkRepresentation defaults =
                new OrganizationIdentityProviderLinkRepresentation(organizationId);
        defaults.setAutoMembership(Boolean.TRUE);
        defaults.setMembershipType("UNMANAGED");
        return defaults;
    }

    private static Set<String> getConfiguredIdentityProviderAliases(OrganizationRepresentation organization) {
        List<IdentityProviderRepresentation> identityProviders = organization.getIdentityProviders();
        if (identityProviders == null) return Set.of();

        return identityProviders.stream()
                .map(IdentityProviderRepresentation::getAlias)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private Set<String> getExistingIdentityProviderAliases(String realmName, String orgId) {
        return organizationRepository.getIdentityProviders(realmName, orgId).stream()
                .map(IdentityProviderRepresentation::getAlias)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private void manageMemberships(
            String realmName,
            String orgId,
            OrganizationRepresentation organization,
            Failures failures
    ) {
        List<MemberRepresentation> membersToAdd = organization.getMembers();
        List<MemberRepresentation> existingMembers = organizationRepository.getMembers(realmName, orgId);
        Set<String> existingUsernames = existingMembers.stream()
                .map(MemberRepresentation::getUsername)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (membersToAdd == null || membersToAdd.isEmpty()) {
            if (importConfigProperties.getManaged().getOrganization() == ImportManagedPropertiesValues.FULL) {
                for (MemberRepresentation existing : existingMembers) {
                    if (existing == null || existing.getUsername() == null) continue;

                    try {
                        Optional<UserRepresentation> maybeUser = userRepository.search(realmName, existing.getUsername());
                        if (maybeUser.isPresent() && maybeUser.get().getId() != null) {
                            organizationRepository.removeMember(realmName, orgId, maybeUser.get().getId());
                        }
                    } catch (RuntimeException e) {
                        failures.add("Failed to remove user '" + existing.getUsername()
                                + FROM_ORGANIZATION + organization.getAlias() + "'", e);
                    }
                }
            }
            return;
        }

        for (MemberRepresentation member : membersToAdd) {
            if (member == null || member.getUsername() == null) continue;

            String username = member.getUsername();

            try {
                Optional<UserRepresentation> maybeUser = userRepository.search(realmName, username);
                if (maybeUser.isEmpty()) {
                    failures.add("Cannot add user '" + username + "' to organization '" + organization.getAlias()
                            + "': user not found", null);
                    continue;
                }

                if (!existingUsernames.contains(username)) {
                    organizationRepository.addMember(realmName, orgId, maybeUser.get().getId());
                }
            } catch (RuntimeException e) {
                failures.add("Failed to add user '" + username + "' to organization '" + organization.getAlias() + "'", e);
            }
        }

        if (importConfigProperties.getManaged().getOrganization() == ImportManagedPropertiesValues.FULL) {
            Set<String> configuredUsernames = membersToAdd.stream()
                    .map(MemberRepresentation::getUsername)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            for (MemberRepresentation existing : existingMembers) {
                if (existing == null || existing.getUsername() == null) continue;

                if (!configuredUsernames.contains(existing.getUsername())) {
                    try {
                        Optional<UserRepresentation> maybeUser = userRepository.search(realmName, existing.getUsername());
                        if (maybeUser.isPresent() && maybeUser.get().getId() != null) {
                            organizationRepository.removeMember(realmName, orgId, maybeUser.get().getId());
                        }
                    } catch (RuntimeException e) {
                        failures.add("Failed to remove user '" + existing.getUsername()
                                + FROM_ORGANIZATION + organization.getAlias() + "'", e);
                    }
                }
            }
        }
    }

    private record OrganizationImport(
            OrganizationRepresentation organization,
            List<DeclaredDomain> domains,
            List<DeclaredIdentityProviderLink> identityProviderLinks
    ) {
    }

    /**
     * Collects the errors of one realm's organization import. Every error is logged as a warning right away; whether
     * the import fails at the end depends on {@code import.behaviors.fail-on-organization-error}.
     */
    private static final class Failures {
        private final String realmName;
        private final List<String> messages = new ArrayList<>();

        private Failures(String realmName) {
            this.realmName = realmName;
        }

        private void add(String message, RuntimeException cause) {
            String fullMessage = cause == null ? message : message + ": " + cause.getMessage();
            logger.warn("{} (realm '{}')", fullMessage, realmName);
            messages.add(fullMessage);
        }

        private boolean isEmpty() {
            return messages.isEmpty();
        }

        private int size() {
            return messages.size();
        }

        private List<String> messages() {
            return messages;
        }
    }

    /**
     * A domain as declared in the import; {@code null} means "not declared, keep the current value".
     * An empty {@code identityProviderAlias} removes the routing.
     */
    private record DeclaredDomain(String name, Boolean verified, String identityProviderAlias, Boolean autoRedirect) {
    }

    /**
     * Link settings as declared under an organization's identity-provider entry; {@code null} means that the
     * current value is preserved.
     */
    private record DeclaredIdentityProviderLink(String alias, Boolean autoMembership, String membershipType) {
        private boolean hasSettings() {
            return autoMembership != null || membershipType != null;
        }
    }
}
