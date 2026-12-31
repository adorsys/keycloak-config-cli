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
import de.adorsys.keycloak.config.repository.OrganizationInvitationRepository;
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
    private static final String GROUPS = "groups";
    private static final String AUTO_MEMBERSHIP = "autoMembership";
    private static final String MEMBERSHIP_TYPE = "membershipType";
    private static final String IDP_LINK_SETTINGS_MIN_VERSION = "26.8";
    private static final String INVITATIONS_MIN_VERSION = "26.5";

    private final OrganizationRepository organizationRepository;
    private final OrganizationInvitationRepository invitationRepository;
    private final UserRepository userRepository;
    private final ImportConfigProperties importConfigProperties;
    private final KeycloakProvider keycloakProvider;
    private final OrganizationGroupImportService organizationGroupImportService;
    private final OrganizationInvitationLock invitationLock;

    public OrganizationImportService(
            OrganizationRepository organizationRepository,
            OrganizationInvitationRepository invitationRepository,
            UserRepository userRepository,
            ImportConfigProperties importConfigProperties,
            KeycloakProvider keycloakProvider,
            OrganizationGroupImportService organizationGroupImportService,
            OrganizationInvitationLock invitationLock
    ) {
        this.organizationRepository = organizationRepository;
        this.invitationRepository = invitationRepository;
        this.userRepository = userRepository;
        this.importConfigProperties = importConfigProperties;
        this.keycloakProvider = keycloakProvider;
        this.organizationGroupImportService = organizationGroupImportService;
        this.invitationLock = invitationLock;
    }

    public void doImport(RealmImport realmImport) {
        List<OrganizationImport> organizations = getOrganizations(realmImport);
        if (organizations == null || organizations.isEmpty()) return;

        String realmName = realmImport.getRealm();

        validateAliases(realmName, organizations);
        createOrUpdateOrDeleteOrganizations(realmName, organizations);
    }

    // Organizations are matched by alias, so an import without a unique alias for each organization cannot be applied
    private static void validateAliases(String realmName, List<OrganizationImport> organizations) {
        Set<String> aliases = new HashSet<>();
        for (OrganizationImport organizationImport : organizations) {
            String alias = organizationImport.organization().getAlias();
            if (alias == null || alias.isBlank()) {
                throw new ImportProcessingException(
                        "Cannot import organization '%s' in realm '%s': alias is missing",
                        organizationImport.organization().getName(), realmName);
            }
            if (!aliases.add(alias)) {
                throw new ImportProcessingException(
                        "Cannot import organizations in realm '%s': alias '%s' is declared more than once", realmName, alias);
            }
        }
    }

    private List<OrganizationImport> getOrganizations(RealmImport realmImport) {
        List<Map<String, Object>> raw = realmImport.getOrganizationsRaw();
        if (raw == null) return null;

        return raw.stream()
                .map(r -> new OrganizationImport(
                        toOrganizationRepresentation(r),
                        getDeclaredDomains(r),
                        getDeclaredIdentityProviderLinks(r),
                        OrganizationGroupImportService.parse(r).orElse(null)))
                .toList();
    }

    /**
     * Link settings are project-level import fields rather than properties of Keycloak's
     * {@link IdentityProviderRepresentation}. Remove them before converting the organization while preserving all
     * existing identity-provider properties.
     */
    private static OrganizationRepresentation toOrganizationRepresentation(Map<String, Object> rawOrganization) {
        Map<String, Object> sanitized = new LinkedHashMap<>(rawOrganization);
        // managed through the organization groups API; Keycloak before 26.6 rejects the property
        sanitized.remove(GROUPS);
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

    private void createOrUpdateOrDeleteOrganizations(String realmName, List<OrganizationImport> organizations) {
        // Listing the organizations reads all pages, so this is done once per import. The declared aliases are unique,
        // so an organization created below is never looked up again.
        Map<String, OrganizationRepresentation> existingOrganizations = new LinkedHashMap<>();
        organizationRepository.getAll(realmName)
                .forEach(organization -> existingOrganizations.put(organization.getAlias(), organization));

        List<OrganizationRepresentation> omittedOrganizations = getOrganizationsToDelete(organizations, existingOrganizations);
        checkInvitations(realmName, omittedOrganizations);

        // A dry run cannot read an organization it only planned to create, so its planning can stop in the loop below.
        // It deletes nothing, so plan the deletions first to always show them.
        boolean dryRun = importConfigProperties.isDryRun();
        if (dryRun) {
            deleteOrganizations(realmName, omittedOrganizations);
        }

        for (OrganizationImport organization : organizations) {
            createOrUpdateOrganization(
                    realmName, organization, existingOrganizations.get(organization.organization().getAlias()));
        }

        // Only after all declared organizations were imported: a failed import must not delete any organization
        if (!dryRun) {
            deleteOrganizations(realmName, omittedOrganizations);
        }
    }

    private List<OrganizationRepresentation> getOrganizationsToDelete(
            List<OrganizationImport> organizations,
            Map<String, OrganizationRepresentation> existingOrganizations
    ) {
        if (importConfigProperties.getManaged().getOrganization() != ImportManagedPropertiesValues.FULL) return List.of();

        Set<String> declaredAliases = organizations.stream()
                .map(organization -> organization.organization().getAlias())
                .collect(Collectors.toSet());
        return existingOrganizations.values().stream()
                .filter(organization -> !declaredAliases.contains(organization.getAlias()))
                .toList();
    }

    // Keycloak deletes an organization's invitations with it, and ordinary imports never delete invitations.
    // Check every omitted organization before changing any organization, so the import fails without partial changes.
    private void checkInvitations(String realmName, List<OrganizationRepresentation> omittedOrganizations) {
        if (omittedOrganizations.isEmpty() || !supportsInvitations()) return;

        List<String> aliasesWithInvitations = omittedOrganizations.stream()
                .filter(organization -> invitationRepository.hasInvitations(realmName, organization.getId()))
                .map(OrganizationRepresentation::getAlias)
                .toList();
        if (!aliasesWithInvitations.isEmpty()) {
            throw organizationsWithInvitationsError(realmName, aliasesWithInvitations);
        }
    }

    private void deleteOrganizations(String realmName, List<OrganizationRepresentation> omittedOrganizations) {
        if (omittedOrganizations.isEmpty()) return;

        if (!supportsInvitations()) {
            omittedOrganizations.forEach(organization -> deleteOrganization(realmName, organization));
            return;
        }

        for (OrganizationRepresentation omittedOrganization : omittedOrganizations) {
            invitationLock.withLock(omittedOrganization.getId(), () -> {
                // an invitation can have been sent since checkInvitations
                if (invitationRepository.hasInvitations(realmName, omittedOrganization.getId())) {
                    throw organizationsWithInvitationsError(realmName, List.of(omittedOrganization.getAlias()));
                }
                deleteOrganization(realmName, omittedOrganization);
                return null;
            });
        }
    }

    private boolean supportsInvitations() {
        return VersionUtil.ge(keycloakProvider.getKeycloakVersion(), INVITATIONS_MIN_VERSION);
    }

    private void deleteOrganization(String realmName, OrganizationRepresentation organization) {
        logger.debug("Delete organization '{}' in realm '{}'", organization.getAlias(), realmName);
        organizationRepository.delete(realmName, organization);
    }

    private static ImportProcessingException organizationsWithInvitationsError(String realmName, List<String> aliases) {
        return new ImportProcessingException(
                "Cannot delete organizations %s in realm '%s': they are missing from the import but have invitations,"
                        + " which Keycloak would delete with them. Add them to the import, or delete their invitations"
                        + " in Keycloak and run the import again",
                aliases, realmName);
    }

    /**
     * Keycloak 26.8+ only accepts a domain routed to an identity provider that is linked to the organization.
     * Therefore, identity providers are linked before the organization (and its domain routing) is updated, and
     * unlinked afterwards. A new organization is created without domain routing, which the update then sets.
     */
    private void createOrUpdateOrganization(
            String realmName,
            OrganizationImport organizationImport,
            OrganizationRepresentation listedOrganization
    ) {
        OrganizationRepresentation organization = organizationImport.organization();
        String organizationAlias = organization.getAlias();

        String organizationId;
        if (listedOrganization != null) {
            organizationId = listedOrganization.getId();
        } else {
            logger.debug("Create organization '{}' in realm '{}'", organizationAlias, realmName);
            organizationId = organizationRepository.create(realmName, withoutDomainRouting(organizationImport));
        }
        // the list may leave out details such as attributes
        OrganizationRepresentation existingOrganization = organizationRepository.getById(realmName, organizationId);

        addIdentityProviderAssociations(realmName, organizationId, organization);
        updateIdentityProviderLinkSettings(realmName, organizationId, organizationImport);
        updateOrganizationIfNecessary(realmName, organizationImport, existingOrganization);
        removeIdentityProviderAssociations(realmName, organizationId, organization);
        manageMemberships(realmName, organizationId, organization);
        // after the memberships: only organization members can join organization groups
        organizationGroupImportService.importGroups(realmName, organizationId, organizationAlias, organizationImport.groups());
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

    private void addIdentityProviderAssociations(
            String realmName,
            String orgId,
            OrganizationRepresentation organization
    ) {
        Set<String> configuredAliases = getConfiguredIdentityProviderAliases(organization);
        if (configuredAliases.isEmpty()) return;

        Set<String> existingAliases = getExistingIdentityProviderAliases(realmName, orgId);
        for (String idpAlias : configuredAliases) {
            if (!existingAliases.contains(idpAlias)) {
                organizationRepository.addIdentityProvider(realmName, orgId, idpAlias);
            }
        }
    }

    private void removeIdentityProviderAssociations(
            String realmName,
            String orgId,
            OrganizationRepresentation organization
    ) {
        if (importConfigProperties.getManaged().getOrganization() != ImportManagedPropertiesValues.FULL) return;

        Set<String> configuredAliases = getConfiguredIdentityProviderAliases(organization);
        for (String existingAlias : getExistingIdentityProviderAliases(realmName, orgId)) {
            if (!configuredAliases.contains(existingAlias)) {
                organizationRepository.removeIdentityProvider(realmName, orgId, existingAlias);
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
            OrganizationRepresentation organization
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

                    Optional<UserRepresentation> maybeUser = userRepository.search(realmName, existing.getUsername());
                    if (maybeUser.isPresent() && maybeUser.get().getId() != null) {
                        organizationRepository.removeMember(realmName, orgId, maybeUser.get().getId());
                    }
                }
            }
            return;
        }

        for (MemberRepresentation member : membersToAdd) {
            if (member == null || member.getUsername() == null) continue;

            String username = member.getUsername();

            if (existingUsernames.contains(username)) continue;

            UserRepresentation user = userRepository.search(realmName, username)
                    .orElseThrow(() -> new ImportProcessingException(
                            "Cannot add user '%s' to organization '%s' in realm '%s': user not found",
                            username, organization.getAlias(), realmName));
            organizationRepository.addMember(realmName, orgId, user.getId());
        }

        if (importConfigProperties.getManaged().getOrganization() == ImportManagedPropertiesValues.FULL) {
            Set<String> configuredUsernames = membersToAdd.stream()
                    .map(MemberRepresentation::getUsername)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());

            for (MemberRepresentation existing : existingMembers) {
                if (existing == null || existing.getUsername() == null) continue;

                if (!configuredUsernames.contains(existing.getUsername())) {
                    Optional<UserRepresentation> maybeUser = userRepository.search(realmName, existing.getUsername());
                    if (maybeUser.isPresent() && maybeUser.get().getId() != null) {
                        organizationRepository.removeMember(realmName, orgId, maybeUser.get().getId());
                    }
                }
            }
        }
    }

    private record OrganizationImport(
            OrganizationRepresentation organization,
            List<DeclaredDomain> domains,
            List<DeclaredIdentityProviderLink> identityProviderLinks,
            List<OrganizationGroupImportService.DeclaredGroup> groups
    ) {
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
