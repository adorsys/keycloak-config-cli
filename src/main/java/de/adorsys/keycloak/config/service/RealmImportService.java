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

import de.adorsys.keycloak.config.exception.ImportProcessingException;
import de.adorsys.keycloak.config.exception.KeycloakRepositoryException;
import de.adorsys.keycloak.config.model.RealmImport;
import de.adorsys.keycloak.config.properties.ImportConfigProperties;
import de.adorsys.keycloak.config.provider.KeycloakProvider;
import de.adorsys.keycloak.config.repository.RealmRepository;
import de.adorsys.keycloak.config.service.checksum.ChecksumService;
import de.adorsys.keycloak.config.service.dryrun.DryRunPlan;
import de.adorsys.keycloak.config.service.state.StateService;
import de.adorsys.keycloak.config.util.CloneUtil;
import org.keycloak.representations.idm.RealmRepresentation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Service;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import jakarta.ws.rs.NotFoundException;

@Service
@ConditionalOnProperty(prefix = "run", name = "operation", havingValue = "IMPORT", matchIfMissing = true)
public class RealmImportService {
    static final String[] ignoredPropertiesForRealmImport = new String[] {
            "authenticatorConfig",
            "clients",
            "roles",
            "users",
            "groups",
            "defaultGroups",
            "identityProviders",
            "organizations",
            "browserFlow",
            "directGrantFlow",
            "clientAuthenticationFlow",
            "dockerAuthenticationFlow",
            "registrationFlow",
            "resetCredentialsFlow",
            "firstBrokerLoginFlow",
            "components",
            "authenticationFlows",
            "scopeMappings",
            "clientScopeMappings",
            "clientScopes",
            "requiredActions",
            "defaultDefaultClientScopes",
            "defaultOptionalClientScopes",
            "clientProfiles",
            "clientPolicies",
    };

    private static final Logger logger = LoggerFactory.getLogger(RealmImportService.class);
    private final KeycloakProvider keycloakProvider;
    private final RealmRepository realmRepository;
    private final OtpPolicyImportService otpPolicyImportService;

    private final UserImportService userImportService;
    private final UserProfileImportService userProfileImportService;

    private final ClientPoliciesImportService clientPoliciesImportService;

    private final RoleImportService roleImportService;
    private final ClientImportService clientImportService;
    private final ClientScopeImportService clientScopeImportService;
    private final GroupImportService groupImportService;
    private final DefaultGroupsImportService defaultGroupsImportService;
    private final ComponentImportService componentImportService;
    private final AuthenticationFlowsImportService authenticationFlowsImportService;
    private final AuthenticatorConfigImportService authenticatorConfigImportService;
    private final RequiredActionsImportService requiredActionsImportService;
    private final ScopeMappingImportService scopeMappingImportService;
    private final ClientAuthorizationImportService clientAuthorizationImportService;
    private final ClientScopeMappingImportService clientScopeMappingImportService;
    private final IdentityProviderImportService identityProviderImportService;
    private final MessageBundleImportService messageBundleImportService;
    private final WorkflowImportService workflowImportService;

    private final ImportConfigProperties importProperties;

    private final ApplicationContext applicationContext;

    private final ChecksumService checksumService;
    private final StateService stateService;
    private final DryRunPlan dryRunPlan;

    @Autowired
    public RealmImportService(
            ImportConfigProperties importProperties,
            KeycloakProvider keycloakProvider,
            RealmRepository realmRepository,
            UserImportService userImportService,
            UserProfileImportService userProfileImportService,
            ClientPoliciesImportService clientPoliciesImportService,
            RoleImportService roleImportService,
            ClientImportService clientImportService,
            GroupImportService groupImportService,
            ClientScopeImportService clientScopeImportService,
            DefaultGroupsImportService defaultGroupsImportService,
            ComponentImportService componentImportService,
            AuthenticationFlowsImportService authenticationFlowsImportService,
            AuthenticatorConfigImportService authenticatorConfigImportService,
            RequiredActionsImportService requiredActionsImportService,
            ScopeMappingImportService scopeMappingImportService,
            ClientAuthorizationImportService clientAuthorizationImportService,
            ClientScopeMappingImportService clientScopeMappingImportService,
            IdentityProviderImportService identityProviderImportService,
            ApplicationContext applicationContext,
            MessageBundleImportService messageBundleImportService,
            WorkflowImportService workflowImportService,
            OtpPolicyImportService otpPolicyImportService,
            ChecksumService checksumService,
            StateService stateService,
            DryRunPlan dryRunPlan) {
        this.importProperties = importProperties;
        this.keycloakProvider = keycloakProvider;
        this.realmRepository = realmRepository;
        this.userImportService = userImportService;
        this.userProfileImportService = userProfileImportService;
        this.clientPoliciesImportService = clientPoliciesImportService;
        this.roleImportService = roleImportService;
        this.clientImportService = clientImportService;
        this.groupImportService = groupImportService;
        this.clientScopeImportService = clientScopeImportService;
        this.defaultGroupsImportService = defaultGroupsImportService;
        this.componentImportService = componentImportService;
        this.authenticationFlowsImportService = authenticationFlowsImportService;
        this.authenticatorConfigImportService = authenticatorConfigImportService;
        this.requiredActionsImportService = requiredActionsImportService;
        this.scopeMappingImportService = scopeMappingImportService;
        this.clientAuthorizationImportService = clientAuthorizationImportService;
        this.clientScopeMappingImportService = clientScopeMappingImportService;
        this.identityProviderImportService = identityProviderImportService;
        this.applicationContext = applicationContext;
        this.messageBundleImportService = messageBundleImportService;
        this.workflowImportService = workflowImportService;
        this.otpPolicyImportService = otpPolicyImportService;
        this.checksumService = checksumService;
        this.stateService = stateService;
        this.dryRunPlan = dryRunPlan;
    }

    public void doImport(RealmImport realmImport) {
        String realmName = realmImport.getRealm();
        boolean realmExists = realmRepository.exists(realmName);
        if (importProperties.isDryRun() && dryRunPlan.hasChangesInRealm(realmName)) {
            dryRunPlan.markRepeatedRealm(realmName);
            if (!realmExists) {
                return;
            }
        }

        if (realmExists) {
            updateRealmIfNecessary(realmImport);
        } else {
            createRealm(realmImport);
        }
    }

    private void updateRealmIfNecessary(RealmImport realmImport) {
        if (importProperties.isDryRun() || !importProperties.getCache().isEnabled() || checksumService.hasToBeUpdated(realmImport)) {
            setEventsEnabledWorkaround(realmImport);
            updateRealm(realmImport);
        } else {
            logger.debug(
                    "No need to update realm '{}', import checksum same: '{}'",
                    realmImport.getRealm(),
                    realmImport.getChecksum());
        }
    }

    private void setEventsEnabledWorkaround(RealmImport realmImport) {
        // https://github.com/adorsys/keycloak-config-cli/issues/338
        if (realmImport.isEventsEnabled() != null) {
            return;
        }

        Boolean existingEventsEnabled = realmRepository.get(realmImport.getRealm()).isEventsEnabled();
        realmImport.setEventsEnabled(existingEventsEnabled);
    }

    private void createRealm(RealmImport realmImport) {
        logger.debug("Creating realm '{}' ...", realmImport.getRealm());

        RealmRepresentation realm = CloneUtil.deepClone(realmImport, RealmRepresentation.class,
                ignoredPropertiesForRealmImport);
        realmRepository.create(realm);
        if (importProperties.isDryRun()) {
            return;
        }

        // refresh the access token to update the scopes. See:
        // https://github.com/adorsys/keycloak-config-cli/issues/339
        keycloakProvider.refreshToken();

        stateService.loadState(realmImport);
        configureRealm(realmImport, realm);
    }

    private void updateRealm(RealmImport realmImport) {
        logger.debug("Updating realm '{}'...", realmImport.getRealm());

        RealmRepresentation realm = CloneUtil.deepClone(realmImport, RealmRepresentation.class,
                ignoredPropertiesForRealmImport);

        RealmRepresentation existingRealm = realmRepository.get(realmImport.getRealm());

        if (realm.getEventsExpiration() == null && existingRealm.getEventsExpiration() != null) {
            realm.setEventsExpiration(existingRealm.getEventsExpiration());
        }

        otpPolicyImportService.updateOtpPolicy(realmImport.getRealm(), realm);
        stateService.loadState(realm);

        if (!importProperties.isDryRun() || !CloneUtil.deepEquals(existingRealm, CloneUtil.patch(existingRealm, realm))) {
            realmRepository.update(realm);
        }

        configureRealm(realmImport, realm);
    }

    private void importOtpPolicy(RealmImport realmImport) {
        RealmRepresentation realmConfig = realmRepository.get(realmImport.getRealm());
        if (realmConfig.getOtpPolicyAlgorithm() != null) {
            otpPolicyImportService.updateOtpPolicy(
                    realmImport.getRealm(),
                    realmConfig);
        }
    }

    private void configureRealm(RealmImport realmImport, RealmRepresentation existingRealm) {
        try {
            runImportStages(realmImport, existingRealm);
        } catch (RuntimeException error) {
            if (!importProperties.isDryRun()) {
                prepareNextImport(realmImport, error);
            }
            throw error;
        }

        if (importProperties.isDryRun()) {
            logger.debug("Dry-run: skipping state and checksum updates for realm '{}'", realmImport.getRealm());
            return;
        }

        stateService.doImport(realmImport);
        checksumService.doImport(realmImport);
    }

    /**
     * The realm is partly imported. Without this, the next import would not know which resources this one created,
     * and would skip the realm if it gets the file of the last successful import again.
     */
    private void prepareNextImport(RealmImport realmImport, RuntimeException error) {
        // in this order, because saving the state also writes back the attributes that were loaded before the import
        for (Runnable step : List.<Runnable>of(
                () -> stateService.saveCreatedResources(realmImport),
                () -> checksumService.removeChecksum(realmImport))) {
            try {
                step.run();
            } catch (RuntimeException stepError) {
                logger.warn("Cannot record that the import of realm '{}' is incomplete. "
                        + "Resources it created may have to be deleted manually: {}", realmImport.getRealm(), stepError.getMessage());
                error.addSuppressed(stepError);
            }
        }
    }

    private void runImportStages(RealmImport realmImport, RealmRepresentation existingRealm) {
        String realmName = realmImport.getRealm();
        runImportStage(realmName, "otp-policy", () -> importOtpPolicy(realmImport));
        runImportStage(realmName, "client-scopes", () -> clientScopeImportService.doImport(realmImport));
        runImportStage(realmName, "default-client-scopes", () -> clientScopeImportService.updateDefaultClientScopes(realmImport, existingRealm));
        runImportStage(realmName, "client-policies", () -> clientPoliciesImportService.doImport(realmImport));
        runImportStage(realmName, "clients", () -> clientImportService.doImport(realmImport));
        runImportStage(realmName, "roles", () -> roleImportService.doImport(realmImport));
        runImportStage(realmName, "groups", () -> groupImportService.importGroups(realmImport));
        runImportStage(realmName, "default-groups", () -> defaultGroupsImportService.doImport(realmImport));
        runImportStage(realmName, "components", () -> componentImportService.doImport(realmImport));
        runImportStage(realmName, "user-profile", () -> userProfileImportService.doImport(realmImport));
        runImportStage(realmName, "users", () -> userImportService.doImport(realmImport));
        runImportStage(realmName, "required-actions", () -> requiredActionsImportService.doImport(realmImport));
        runImportStage(realmName, "authentication-flows", () -> authenticationFlowsImportService.doImport(realmImport));
        runImportStage(realmName, "authenticator-configs", () -> authenticatorConfigImportService.doImport(realmImport));
        runImportStage(realmName, "client-dependencies", () ->
                clientImportService.doImportDependencies(realmImport, importProperties.isDryRun() ? dryRunPlan : null));
        runImportStage(realmName, "default-client-scopes", () -> clientScopeImportService.updateDefaultClientScopes(realmImport, existingRealm));
        runImportStage(realmName, "identity-providers", () -> identityProviderImportService.doImport(realmImport));
        runImportStage(realmName, "organizations", () -> invokeOrganizationImportIfAvailable(realmImport));
        runImportStage(realmName, "client-authorization", () -> clientAuthorizationImportService.doImport(realmImport));
        runImportStage(realmName, "scope-mappings", () -> scopeMappingImportService.doImport(realmImport));
        runImportStage(realmName, "client-scope-mappings", () -> clientScopeMappingImportService.doImport(realmImport));
        runImportStage(realmName, "client-scope-orphans", () -> clientScopeImportService.doRemoveOrphan(realmImport));
        runImportStage(realmName, "message-bundles", () -> messageBundleImportService.doImport(realmImport));
        runImportStage(realmName, "workflows", () -> workflowImportService.doImport(realmImport));
    }

    private void runImportStage(String realm, String stageName, Runnable stage) {
        try {
            stage.run();
        } catch (RuntimeException error) {
            if (!importProperties.isDryRun() || !dryRunPlan.hasCreationInRealm(realm) || !isMissingResource(error)) {
                throw error;
            }
            dryRunPlan.markIncomplete(realm, stageName);
        }
    }

    private static boolean isMissingResource(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof NotFoundException) {
                return true;
            }
            if ((cause instanceof KeycloakRepositoryException || cause instanceof ImportProcessingException)
                    && cause.getMessage() != null && cause.getMessage().startsWith("Cannot find ")) {
                return true;
            }
        }
        return false;
    }

    private void invokeOrganizationImportIfAvailable(RealmImport realmImport) {
        try {
            Class<?> clazz = Class.forName("de.adorsys.keycloak.config.service.OrganizationImportService");
            Object bean = applicationContext.getBean(clazz);
            Method doImport = clazz.getMethod("doImport", RealmImport.class);
            doImport.invoke(bean, realmImport);
        } catch (ClassNotFoundException e) {
            warnIfOrganizationsDeclared(realmImport, "is not available on the classpath "
                    + "(this keycloak-config-cli build was compiled without organization support)");
        } catch (NoSuchBeanDefinitionException e) {
            warnIfOrganizationsDeclared(realmImport, "is not registered "
                    + "(the target Keycloak version does not support organizations)");
        } catch (InvocationTargetException e) {
            // an import error of the organizations, which must fail the import like any other import error
            if (e.getCause() instanceof RuntimeException cause) throw cause;
            throw new ImportProcessingException("Cannot import organizations of realm '" + realmImport.getRealm() + "'", e.getCause());
        } catch (ReflectiveOperationException e) {
            logger.warn("Failed to invoke OrganizationImportService: {}", e.getMessage());
        }
    }

    /**
     * Logs at WARN level when a realm import actually declares organizations but the organization
     * import service could not be invoked, so a silently dropped feature becomes visible. When no
     * organizations are declared, the (expected) absence is only logged at DEBUG level.
     */
    private void warnIfOrganizationsDeclared(RealmImport realmImport, String reason) {
        List<Map<String, Object>> organizations = realmImport.getOrganizationsRaw();
        if (organizations != null && !organizations.isEmpty()) {
            logger.warn("Realm '{}' declares {} organization(s), but the organization import service {}. "
                            + "The 'organizations' section was ignored.",
                    realmImport.getRealm(), organizations.size(), reason);
        } else {
            logger.debug("OrganizationImportService {}.", reason);
        }
    }
}
