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

package de.adorsys.keycloak.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

@ConfigurationProperties(prefix = "import", ignoreUnknownFields = false)
@Validated
@SuppressWarnings({"java:S107"})
public class ImportConfigProperties {
    public static final String REALM_STATE_ATTRIBUTE_COMMON_PREFIX = "de.adorsys.keycloak.config";
    public static final String REALM_CHECKSUM_ATTRIBUTE_PREFIX_KEY = REALM_STATE_ATTRIBUTE_COMMON_PREFIX + ".import-checksum-{0}";
    public static final String REALM_STATE_ATTRIBUTE_PREFIX_KEY = REALM_STATE_ATTRIBUTE_COMMON_PREFIX + ".state-{0}-{1}";

    @NotNull
    private final boolean validate;

    @NotNull
    private final boolean parallel;

    @NotNull
    private final boolean dryRun;

    @Valid
    private final ImportFilesProperties files;

    @Valid
    private final ImportVarSubstitutionProperties varSubstitution;

    @Valid
    private final ImportBehaviorsProperties behaviors;

    @Valid
    private final ImportCacheProperties cache;

    @Valid
    private final ImportManagedProperties managed;

    @Valid
    private final ImportRemoteStateProperties remoteState;

    @Valid
    private final ImportUsersProperties users;

    @Valid
    private final ImportProtectedRolesProperties protectedRoles;

    @Valid
    private final ImportReportProperties report;

    public ImportConfigProperties(@DefaultValue("true") boolean validate,
                                  @DefaultValue("false") boolean parallel,
                                  @DefaultValue("false") boolean dryRun,
                                  @DefaultValue ImportFilesProperties files,
                                  @DefaultValue ImportVarSubstitutionProperties varSubstitution,
                                  @DefaultValue ImportBehaviorsProperties behaviors,
                                  @DefaultValue ImportCacheProperties cache,
                                  @DefaultValue ImportManagedProperties managed,
                                  @DefaultValue ImportRemoteStateProperties remoteState,
                                  @DefaultValue ImportUsersProperties users,
                                  @DefaultValue ImportProtectedRolesProperties protectedRoles,
                                  @DefaultValue ImportReportProperties report
    ) {
        this.validate = validate;
        this.parallel = parallel;
        this.dryRun = dryRun;
        this.files = files;
        this.varSubstitution = varSubstitution;
        this.behaviors = behaviors;
        this.cache = cache;
        this.managed = managed;
        this.remoteState = remoteState;
        this.users = users;
        this.protectedRoles = protectedRoles;
        this.report = report;
    }

    public boolean isValidate() {
        return validate;
    }

    public boolean isParallel() {
        return parallel;
    }

    public boolean isDryRun() {
        return dryRun;
    }

    public ImportFilesProperties getFiles() {
        return files;
    }

    public ImportVarSubstitutionProperties getVarSubstitution() {
        return varSubstitution;
    }

    public ImportBehaviorsProperties getBehaviors() {
        return behaviors;
    }

    public ImportCacheProperties getCache() {
        return cache;
    }

    public ImportManagedProperties getManaged() {
        return managed;
    }

    public ImportRemoteStateProperties getRemoteState() {
        return remoteState;
    }

    public ImportUsersProperties getUsers() {
        return users;
    }

    public ImportProtectedRolesProperties getProtectedRoles() {
        return protectedRoles;
    }

    public ImportReportProperties getReport() {
        return report;
    }

    public static class ImportReportProperties {
        private final Path file;

        public ImportReportProperties(String file) {
            this.file = file == null || file.isBlank() ? null : Path.of(file);
        }

        /**
         * @return where to write the import report, or {@code null} if no report is wanted
         */
        public Path getFile() {
            return file;
        }
    }

    @SuppressWarnings("unused")
    public static class ImportUsersProperties {
        @NotNull
        private final boolean mergeRoles;

        @NotNull
        private final boolean mergeGroups;

        public ImportUsersProperties(
                @DefaultValue("false") boolean mergeRoles,
                @DefaultValue("false") boolean mergeGroups
        ) {
            this.mergeRoles = mergeRoles;
            this.mergeGroups = mergeGroups;
        }

        public boolean isMergeRoles() {
            return mergeRoles;
        }

        public boolean isMergeGroups() {
            return mergeGroups;
        }
    }

    @SuppressWarnings("unused")
    public static class ImportManagedProperties {
        @NotNull
        private final ImportManagedPropertiesValues requiredAction;

        @NotNull
        private final ImportManagedPropertiesValues group;

        @NotNull
        private final ImportManagedPropertiesValues subGroup;

        @NotNull
        private final ImportManagedPropertiesValues clientScope;

        @NotNull
        private final ImportManagedPropertiesValues scopeMapping;

        @NotNull
        private final ImportManagedPropertiesValues clientScopeMapping;

        @NotNull
        private final ImportManagedPropertiesValues component;

        @NotNull
        private final ImportManagedPropertiesValues subComponent;

        @NotNull
        private final ImportManagedPropertiesValues authenticationFlow;

        @NotNull
        private final ImportManagedPropertiesValues identityProvider;

        @NotNull
        private final ImportManagedPropertiesValues identityProviderMapper;

        @NotNull
        private final ImportManagedPropertiesValues role;

        @NotNull
        private final ImportManagedPropertiesValues client;

        @NotNull
        private final ImportManagedPropertiesValues clientAuthorizationResources;

        @NotNull
        private final ImportManagedPropertiesValues clientAuthorizationPolicies;

        @NotNull
        private final ImportManagedPropertiesValues clientAuthorizationScopes;

        @NotNull
        private final ImportManagedPropertiesValues messageBundles;

        @NotNull
        private final ImportManagedPropertiesValues organization;

        @NotNull
        private final ImportManagedPropertiesValues workflow;

        public ImportManagedProperties(@DefaultValue("FULL") ImportManagedPropertiesValues requiredAction,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues group,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues subGroup,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues clientScope,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues scopeMapping,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues clientScopeMapping,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues component,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues subComponent,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues authenticationFlow,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues identityProvider,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues identityProviderMapper,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues role,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues client,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues clientAuthorizationResources,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues clientAuthorizationPolicies,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues clientAuthorizationScopes,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues messageBundles,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues organization,
                                       @DefaultValue("FULL") ImportManagedPropertiesValues workflow) {
            this.requiredAction = requiredAction;
            this.group = group;
            this.subGroup = subGroup;
            this.clientScope = clientScope;
            this.scopeMapping = scopeMapping;
            this.clientScopeMapping = clientScopeMapping;
            this.component = component;
            this.subComponent = subComponent;
            this.authenticationFlow = authenticationFlow;
            this.identityProvider = identityProvider;
            this.identityProviderMapper = identityProviderMapper;
            this.role = role;
            this.client = client;
            this.clientAuthorizationResources = clientAuthorizationResources;
            this.clientAuthorizationPolicies = clientAuthorizationPolicies;
            this.clientAuthorizationScopes = clientAuthorizationScopes;
            this.messageBundles = messageBundles;
            this.organization = organization;
            this.workflow = workflow;
        }

        public ImportManagedPropertiesValues getRequiredAction() {
            return requiredAction;
        }

        public ImportManagedPropertiesValues getClientScope() {
            return clientScope;
        }

        public ImportManagedPropertiesValues getScopeMapping() {
            return scopeMapping;
        }

        public ImportManagedPropertiesValues getClientScopeMapping() {
            return clientScopeMapping;
        }

        public ImportManagedPropertiesValues getComponent() {
            return component;
        }

        public ImportManagedPropertiesValues getSubComponent() {
            return subComponent;
        }

        public ImportManagedPropertiesValues getAuthenticationFlow() {
            return authenticationFlow;
        }

        public ImportManagedPropertiesValues getGroup() {
            return group;
        }

        public ImportManagedPropertiesValues getSubGroup() {
            return subGroup;
        }

        public ImportManagedPropertiesValues getIdentityProvider() {
            return identityProvider;
        }

        public ImportManagedPropertiesValues getIdentityProviderMapper() {
            return identityProviderMapper;
        }

        public ImportManagedPropertiesValues getRole() {
            return role;
        }

        public ImportManagedPropertiesValues getClient() {
            return client;
        }

        public ImportManagedPropertiesValues getClientAuthorizationResources() {
            return clientAuthorizationResources;
        }

        public ImportManagedPropertiesValues getClientAuthorizationPolicies() {
            return clientAuthorizationPolicies;
        }

        public ImportManagedPropertiesValues getClientAuthorizationScopes() {
            return clientAuthorizationScopes;
        }

        public ImportManagedPropertiesValues getMessageBundles() {
            return messageBundles;
        }

        public ImportManagedPropertiesValues getOrganization() {
            return organization;
        }

        public ImportManagedPropertiesValues getWorkflow() {
            return workflow;
        }

        public enum ImportManagedPropertiesValues {
            FULL, NO_DELETE
        }
    }

    @SuppressWarnings("unused")
    public static class ImportFilesProperties {
        @NotNull
        private final Collection<String> locations;

        @NotNull
        private final Collection<String> excludes;

        @NotNull
        private final boolean includeHiddenFiles;

        @NotNull
        private final int codePointLimit;

        public ImportFilesProperties(Collection<String> locations,
                                     @DefaultValue Collection<String> excludes,
                                     @DefaultValue("false") boolean includeHiddenFiles,
                                     @DefaultValue("104857600") int codePointLimit) {
            this.locations = locations;
            this.excludes = excludes;
            this.includeHiddenFiles = includeHiddenFiles;
            this.codePointLimit = codePointLimit;
        }

        public Collection<String> getLocations() {
            return locations;
        }

        public Collection<String> getExcludes() {
            return excludes;
        }

        public boolean isIncludeHiddenFiles() {
            return includeHiddenFiles;
        }

        public int getCodePointLimit() {
            return codePointLimit;
        }
    }

    @SuppressWarnings("unused")
    public static class ImportVarSubstitutionProperties {
        @NotNull
        private final boolean enabled;

        @NotNull
        private final boolean scriptEvaluationEnabled;

        @NotNull
        private final boolean nested;

        @NotNull
        private final boolean undefinedIsError;

        @NotNull
        private final String prefix;

        @NotNull
        private final String suffix;

        public ImportVarSubstitutionProperties(@DefaultValue("false") boolean enabled,
                                               @DefaultValue("false") boolean scriptEvaluationEnabled,
                                               @DefaultValue("true") boolean nested,
                                               @DefaultValue("true") boolean undefinedIsError,
                                               @DefaultValue("$(") String prefix,
                                               @DefaultValue(")") String suffix) {
            this.enabled = enabled;
            this.scriptEvaluationEnabled = scriptEvaluationEnabled;
            this.nested = nested;
            this.undefinedIsError = undefinedIsError;
            this.prefix = prefix;
            this.suffix = suffix;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public boolean isScriptEvaluationEnabled() {
            return scriptEvaluationEnabled;
        }

        public boolean isNested() {
            return nested;
        }

        public boolean isUndefinedIsError() {
            return undefinedIsError;
        }

        public String getPrefix() {
            return prefix;
        }

        public String getSuffix() {
            return suffix;
        }
    }

    @SuppressWarnings("unused")
    public static class ImportBehaviorsProperties {
        @NotNull
        private final boolean syncUserFederation;

        @NotNull
        private final boolean removeDefaultRoleFromUser;

        @NotNull
        private final boolean skipAttributesForFederatedUser;

        @NotNull
        private final boolean checksumWithCacheKey;

        @NotNull
        private final ChecksumChangedOption checksumChanged;

        @NotNull
        private final Collection<String> userUpdateIgnoredProperties;

        public ImportBehaviorsProperties(boolean syncUserFederation, boolean removeDefaultRoleFromUser, boolean skipAttributesForFederatedUser,
                                         boolean checksumWithCacheKey, @DefaultValue("continue") ChecksumChangedOption checksumChanged,
                                         @DefaultValue("attributes") Collection<String> userUpdateIgnoredProperties) {
            this.syncUserFederation = syncUserFederation;
            this.removeDefaultRoleFromUser = removeDefaultRoleFromUser;
            this.skipAttributesForFederatedUser = skipAttributesForFederatedUser;
            this.checksumWithCacheKey = checksumWithCacheKey;
            this.checksumChanged = checksumChanged;
            this.userUpdateIgnoredProperties = normalizeStringCollection(
                    userUpdateIgnoredProperties == null ? List.of("attributes") : userUpdateIgnoredProperties
            );
        }

        private static Collection<String> normalizeStringCollection(Collection<String> values) {
            if (values == null) return List.of();
            return values.stream()
                    .filter(v -> v != null && !v.trim().isEmpty())
                    .map(String::trim)
                    .collect(Collectors.toList());
        }

        public boolean isSyncUserFederation() {
            return syncUserFederation;
        }

        public boolean isRemoveDefaultRoleFromUser() {
            return removeDefaultRoleFromUser;
        }

        public boolean isSkipAttributesForFederatedUser() {
            return skipAttributesForFederatedUser;
        }

        public boolean isChecksumWithCacheKey() {
            return checksumWithCacheKey;
        }

        public ChecksumChangedOption getChecksumChanged() {
            return checksumChanged;
        }

        public Collection<String> getUserUpdateIgnoredProperties() {
            return userUpdateIgnoredProperties;
        }

        public enum ChecksumChangedOption {
            CONTINUE, FAIL
        }
    }

    @SuppressWarnings("unused")
    public static class ImportCacheProperties {
        @NotNull
        private final boolean enabled;

        @NotNull
        private final String key;

        public ImportCacheProperties(@DefaultValue("true") boolean enabled,
                                     @DefaultValue("default") String key) {
            this.enabled = enabled;
            this.key = key;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public String getKey() {
            return key;
        }
    }

    @SuppressWarnings("unused")
    public static class ImportRemoteStateProperties {
        @NotNull
        private final boolean enabled;

        private final String encryptionKey;

        @Pattern(regexp = "^[A-Fa-f0-9]+$")
        private final String encryptionSalt;

        public ImportRemoteStateProperties(@DefaultValue("true") boolean enabled,
                                           String encryptionKey,
                                           @DefaultValue("2B521C795FBE2F2425DB150CD3700BA9") String encryptionSalt) {
            this.enabled = enabled;
            this.encryptionKey = encryptionKey;
            this.encryptionSalt = encryptionSalt;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public String getEncryptionKey() {
            return encryptionKey;
        }

        public String getEncryptionSalt() {
            return encryptionSalt;
        }
    }

    @SuppressWarnings("unused")
    public static class ImportProtectedRolesProperties {
        @NotNull
        private final ProtectedRolesMode mode;

        @NotNull
        private final Collection<String> realmRoles;

        @NotNull
        private final Map<String, Collection<String>> clientRoles;

        public ImportProtectedRolesProperties(
                @DefaultValue("add") ProtectedRolesMode mode,
                @DefaultValue Collection<String> realmRoles,
                @DefaultValue Map<String, Collection<String>> clientRoles
        ) {
            this.mode = mode;
            this.realmRoles = normalizeStringCollection(realmRoles == null ? List.of() : realmRoles);
            this.clientRoles = normalizeClientRoles(clientRoles);
        }

        private static Collection<String> normalizeStringCollection(Collection<String> values) {
            if (values == null) return List.of();
            return values.stream()
                    .filter(v -> v != null && !v.trim().isEmpty())
                    .map(String::trim)
                    .toList();
        }

        private static Map<String, Collection<String>> normalizeClientRoles(Map<String, Collection<String>> values) {
            if (values == null) return Map.of();
            Map<String, Collection<String>> normalized = new HashMap<>();
            for (Map.Entry<String, Collection<String>> entry : values.entrySet()) {
                if (entry.getKey() == null) continue;
                String trimmedKey = entry.getKey().trim();
                if (trimmedKey.isEmpty()) continue;
                normalized.put(trimmedKey, normalizeStringCollection(entry.getValue()));
            }
            return normalized;
        }

        public ProtectedRolesMode getMode() {
            return mode;
        }

        public Collection<String> getRealmRoles() {
            return realmRoles;
        }

        public Map<String, Collection<String>> getClientRoles() {
            return clientRoles;
        }

        public enum ProtectedRolesMode {
            ADD, REPLACE
        }
    }
}
