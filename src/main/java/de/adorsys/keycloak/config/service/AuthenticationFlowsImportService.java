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
import de.adorsys.keycloak.config.exception.InvalidImportException;
import de.adorsys.keycloak.config.factory.UsedAuthenticationFlowWorkaroundFactory;
import de.adorsys.keycloak.config.model.AuthenticationFlowImport;
import de.adorsys.keycloak.config.model.RealmImport;
import de.adorsys.keycloak.config.properties.ImportConfigProperties;
import de.adorsys.keycloak.config.properties.ImportConfigProperties.ImportManagedProperties.ImportManagedPropertiesValues;
import de.adorsys.keycloak.config.repository.AuthenticationFlowRepository;
import de.adorsys.keycloak.config.repository.IdentityProviderRepository;
import de.adorsys.keycloak.config.repository.RealmRepository;
import de.adorsys.keycloak.config.service.report.ImportReport;
import de.adorsys.keycloak.config.util.AuthenticationFlowUtil;
import de.adorsys.keycloak.config.util.CloneUtil;
import org.keycloak.representations.idm.AuthenticationExecutionExportRepresentation;
import org.keycloak.representations.idm.AuthenticationExecutionInfoRepresentation;
import org.keycloak.representations.idm.AuthenticationFlowRepresentation;
import org.keycloak.representations.idm.IdentityProviderRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * We have to import authentication-flows separately because in case of an existing realmName, keycloak is ignoring or
 * not supporting embedded objects in realm-import's property called "authenticationFlows"
 * <p>
 * Glossar:
 * topLevel-flow: any flow which has the property 'topLevel' set to 'true'. Can contain execution-flows and executions
 * sub-flow: any flow which has the property 'topLevel' set to 'false' and which are related to execution-flows within topLevel-flows
 */
@Service
@ConditionalOnProperty(prefix = "run", name = "operation", havingValue = "IMPORT", matchIfMissing = true)
public class AuthenticationFlowsImportService {
    private static final Logger logger = LoggerFactory.getLogger(AuthenticationFlowsImportService.class);

    private final RealmRepository realmRepository;
    private final AuthenticationFlowRepository authenticationFlowRepository;
    private final ExecutionFlowsImportService executionFlowsImportService;
    private final AuthenticatorConfigImportService authenticatorConfigImportService;
    private final UsedAuthenticationFlowWorkaroundFactory workaroundFactory;
    private final IdentityProviderRepository identityProviderRepository;
    private final ImportReport importReport;

    private final ImportConfigProperties importConfigProperties;

    @Autowired
    public AuthenticationFlowsImportService(
            RealmRepository realmRepository,
            AuthenticationFlowRepository authenticationFlowRepository,
            ExecutionFlowsImportService executionFlowsImportService,
            AuthenticatorConfigImportService authenticatorConfigImportService, UsedAuthenticationFlowWorkaroundFactory workaroundFactory,
            ImportConfigProperties importConfigProperties,
            IdentityProviderRepository identityProviderRepository,
            ImportReport importReport
    ) {
        this.realmRepository = realmRepository;
        this.authenticationFlowRepository = authenticationFlowRepository;
        this.executionFlowsImportService = executionFlowsImportService;
        this.authenticatorConfigImportService = authenticatorConfigImportService;
        this.workaroundFactory = workaroundFactory;
        this.importConfigProperties = importConfigProperties;
        this.identityProviderRepository = identityProviderRepository;
        this.importReport = importReport;
    }

    /**
     * How the import works:
     * Set default flows even if no flow is defined in this import
     * - check the authentication flows:
     * -- if the flow is not present: create the authentication flow
     * -- if the flow is present, check:
     * --- if the flow contains any changes: update the authentication flow, which means: delete and recreate the authentication flow
     * --- if nothing of above: do nothing
     */
    public void doImport(RealmImport realmImport) {
        List<AuthenticationFlowRepresentation> authenticationFlows = realmImport.getAuthenticationFlows();
        if (authenticationFlows == null) {
            setupFlowsInRealm(realmImport);
            return;
        }

        List<AuthenticationFlowRepresentation> topLevelFlowsToImport = AuthenticationFlowUtil.getTopLevelFlows(realmImport);
        createOrUpdateTopLevelFlows(realmImport, topLevelFlowsToImport);
        updateBuiltInFlows(realmImport, authenticationFlows);
        setupFlowsInRealm(realmImport);

        if (importConfigProperties.getManaged().getAuthenticationFlow() == ImportManagedPropertiesValues.FULL) {
            deleteTopLevelFlowsMissingInImport(realmImport, topLevelFlowsToImport);
        }
    }

    private void setupFlowsInRealm(RealmImport realmImport) {
        RealmRepresentation existingRealm = realmRepository.get(realmImport.getRealm());
        boolean compare = importConfigProperties.isDryRun() || importReport.isEnabled();
        RealmRepresentation realm = compare ? CloneUtil.deepClone(existingRealm) : existingRealm;

        realm.setBrowserFlow(realmImport.getBrowserFlow());
        realm.setDirectGrantFlow(realmImport.getDirectGrantFlow());
        realm.setClientAuthenticationFlow(realmImport.getClientAuthenticationFlow());
        realm.setDockerAuthenticationFlow(realmImport.getDockerAuthenticationFlow());
        realm.setRegistrationFlow(realmImport.getRegistrationFlow());
        realm.setResetCredentialsFlow(realmImport.getResetCredentialsFlow());

        // firstBrokerLoginFlow is only available in Keycloak 24+
        String firstBrokerLoginFlow = getFirstBrokerLoginFlow(realmImport);
        if (firstBrokerLoginFlow != null) {
            setFirstBrokerLoginFlow(realm, firstBrokerLoginFlow);
        }

        // null flow bindings are ignored by Keycloak on update, so only unset bindings can make this a no-op
        boolean unchanged = compare && CloneUtil.deepEquals(existingRealm, CloneUtil.patch(existingRealm, realm));
        if (!unchanged) {
            realmRepository.update(realm);
        } else if (!importConfigProperties.isDryRun()) {
            importReport.ignoreChanges(() -> realmRepository.update(realm));
        }
    }

    /**
     * Gets the firstBrokerLoginFlow using reflection to support Keycloak versions
     * below 24.
     */
    private String getFirstBrokerLoginFlow(RealmImport realmImport) {
        try {
            return (String) RealmImport.class.getMethod("getFirstBrokerLoginFlow").invoke(realmImport);
        } catch (NoSuchMethodException e) {
            // Method not available in Keycloak < 24
            return null;
        } catch (Exception e) {
            logger.warn("Failed to get firstBrokerLoginFlow: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Sets the firstBrokerLoginFlow using reflection to support Keycloak versions
     * below 24.
     */
    private void setFirstBrokerLoginFlow(RealmRepresentation realm, String firstBrokerLoginFlow) {
        try {
            RealmRepresentation.class.getMethod("setFirstBrokerLoginFlow", String.class)
                    .invoke(realm, firstBrokerLoginFlow);
        } catch (NoSuchMethodException e) {
            // Method not available in Keycloak < 24, ignore
            logger.debug("setFirstBrokerLoginFlow not available in this Keycloak version");
        } catch (Exception e) {
            logger.warn("Failed to set firstBrokerLoginFlow: {}", e.getMessage());
        }
    }

    /**
     * creates or updates only the top-level flows and its executions or
     * execution-flows
     */
    private void createOrUpdateTopLevelFlows(RealmImport realmImport, List<AuthenticationFlowRepresentation> topLevelFlowsToImport) {
        for (AuthenticationFlowRepresentation topLevelFlowToImport : topLevelFlowsToImport) {
            if (!topLevelFlowToImport.isBuiltIn()) {
                createOrUpdateTopLevelFlow(realmImport, topLevelFlowToImport);
            }
        }
    }

    /**
     * creates or updates only the top-level flow and its executions or execution-flows
     */
    private void createOrUpdateTopLevelFlow(
            RealmImport realmImport,
            AuthenticationFlowRepresentation topLevelFlowToImport
    ) {
        String alias = topLevelFlowToImport.getAlias();

        Optional<AuthenticationFlowRepresentation> maybeTopLevelFlow = authenticationFlowRepository.searchByAlias(realmImport.getRealm(), alias);

        if (maybeTopLevelFlow.isPresent()) {
            AuthenticationFlowRepresentation existingTopLevelFlow = maybeTopLevelFlow.get();
            updateTopLevelFlowIfNeeded(realmImport, topLevelFlowToImport, existingTopLevelFlow);
        } else {
            createTopLevelFlow(realmImport, topLevelFlowToImport);
        }
    }

    private void createTopLevelFlow(RealmImport realmImport, AuthenticationFlowRepresentation topLevelFlowToImport) {
        logger.debug("Creating top-level flow: {}", topLevelFlowToImport.getAlias());
        authenticationFlowRepository.createTopLevel(realmImport.getRealm(), topLevelFlowToImport);

        AuthenticationFlowRepresentation createdTopLevelFlow = authenticationFlowRepository.getByAlias(
                realmImport.getRealm(), topLevelFlowToImport.getAlias()
        );
        executionFlowsImportService.createExecutionsAndExecutionFlows(realmImport, topLevelFlowToImport, createdTopLevelFlow);
    }

    private void updateTopLevelFlowIfNeeded(
            RealmImport realmName,
            AuthenticationFlowRepresentation topLevelFlowToImport,
            AuthenticationFlowRepresentation existingAuthenticationFlow
    ) {
        boolean hasToBeUpdated = hasAuthenticationFlowToBeUpdated(topLevelFlowToImport, existingAuthenticationFlow)
                || hasAnySubFlowToBeUpdated(realmName, topLevelFlowToImport);

        if (hasToBeUpdated) {
            logger.debug("Recreate top-level flow: {}", topLevelFlowToImport.getAlias());
            recreateTopLevelFlow(realmName, topLevelFlowToImport, existingAuthenticationFlow);
        } else {
            logger.debug("No need to update flow: {}", topLevelFlowToImport.getAlias());
        }
    }

    private boolean hasAnySubFlowToBeUpdated(
            RealmImport realmImport,
            AuthenticationFlowRepresentation topLevelFlowToImport
    ) {
        List<AuthenticationFlowRepresentation> subFlows = getAllSubFlows(realmImport, topLevelFlowToImport);

        for (AuthenticationFlowRepresentation subFlowToImport : subFlows) {
            if (isSubFlowNotExistingOrHasToBeUpdated(realmImport, topLevelFlowToImport, subFlowToImport)) {
                return true;
            }
        }

        return false;
    }

    private List<AuthenticationFlowRepresentation> getAllSubFlows(RealmImport realmImport,
            AuthenticationFlowRepresentation topLevelFlowToImport) {

        final List<AuthenticationFlowRepresentation> subFlows = AuthenticationFlowUtil.getSubFlowsForTopLevelFlow(
                realmImport, topLevelFlowToImport);
        final List<AuthenticationFlowRepresentation> allSubFlows = new ArrayList<>(subFlows);

        for (AuthenticationFlowRepresentation subflow : subFlows) {
            allSubFlows.addAll(getAllSubFlows(realmImport, subflow));
        }

        return allSubFlows;
    }

    private boolean isSubFlowNotExistingOrHasToBeUpdated(
            RealmImport realmImport,
            AuthenticationFlowRepresentation topLevelFlowToImport,
            AuthenticationFlowRepresentation subFlowToImport
    ) {
        Optional<AuthenticationExecutionInfoRepresentation> maybeSubFlow = authenticationFlowRepository.searchSubFlow(
                realmImport.getRealm(), topLevelFlowToImport.getAlias(), subFlowToImport.getAlias()
        );

        return maybeSubFlow
                .map(authenticationExecutionInfoRepresentation -> hasExistingSubFlowToBeUpdated(
                        realmImport, subFlowToImport, authenticationExecutionInfoRepresentation
                ))
                .orElse(true);
    }

    private boolean hasExistingSubFlowToBeUpdated(
            RealmImport realmImport,
            AuthenticationFlowRepresentation subFlowToImport,
            AuthenticationExecutionInfoRepresentation existingSubExecutionFlow
    ) {
        AuthenticationFlowRepresentation existingSubFlow = authenticationFlowRepository.getFlowById(
                realmImport.getRealm(), existingSubExecutionFlow.getFlowId()
        );

        return hasAuthenticationFlowToBeUpdated(subFlowToImport, existingSubFlow);
    }

    /**
     * Checks if the authentication flow to import and the existing representation differs in any property except "id" and:
     *
     * @param authenticationFlowToImport the top-level or non-top-level flow coming from import file
     * @param existingAuthenticationFlow the existing top-level or non-top-level flow in keycloak
     * @return true if there is any change, false if not
     */
    private boolean hasAuthenticationFlowToBeUpdated(
            AuthenticationFlowRepresentation authenticationFlowToImport,
            AuthenticationFlowRepresentation existingAuthenticationFlow
    ) {
        AuthenticationFlowRepresentation normalizedToImport = normalizeForComparison(authenticationFlowToImport);
        AuthenticationFlowRepresentation normalizedExisting = normalizeForComparison(existingAuthenticationFlow);

        return !CloneUtil.deepEquals(
                normalizedToImport,
                normalizedExisting,
                "id"
        );
    }

    @SuppressWarnings("deprecation")
    private AuthenticationFlowRepresentation normalizeForComparison(AuthenticationFlowRepresentation flow) {
        if (flow == null) {
            return null;
        }

        AuthenticationFlowRepresentation normalized = CloneUtil.deepClone(flow, "id");

        if (normalized.getDescription() == null) {
            normalized.setDescription("");
        }

        List<AuthenticationExecutionExportRepresentation> executions = normalized.getAuthenticationExecutions();
        if (executions != null) {
            for (AuthenticationExecutionExportRepresentation execution : executions) {
                boolean isFlow = Boolean.TRUE.equals(execution.isAutheticatorFlow())
                        || Boolean.TRUE.equals(execution.isAuthenticatorFlow());
                execution.setAutheticatorFlow(isFlow);
                execution.setAuthenticatorFlow(isFlow);
            }

            executions.sort(
                    Comparator.comparing(AuthenticationExecutionExportRepresentation::getPriority, Comparator.nullsFirst(Integer::compareTo))
                            .thenComparing(AuthenticationExecutionExportRepresentation::getAuthenticator, Comparator.nullsFirst(String::compareTo))
                            .thenComparing(AuthenticationExecutionExportRepresentation::getFlowAlias, Comparator.nullsFirst(String::compareTo))
            );

            for (int i = 0; i < executions.size(); i++) {
                executions.get(i).setPriority(i);
            }
        }

        return normalized;
    }

    private void updateBuiltInFlows(
            RealmImport realmImport,
            List<AuthenticationFlowRepresentation> flowsToImport
    ) {
        for (AuthenticationFlowRepresentation flowToImport : flowsToImport) {
            if (!flowToImport.isBuiltIn()) continue;

            String flowAlias = flowToImport.getAlias();
            Optional<AuthenticationFlowRepresentation> maybeFlow = authenticationFlowRepository
                    .searchByAlias(realmImport.getRealm(), flowAlias);

            if (maybeFlow.isEmpty()) {
                throw new InvalidImportException(String.format(
                        "Cannot create flow '%s' in realm '%s': Unable to create built-in flows.",
                        flowToImport.getAlias(), realmImport.getRealm()
                ));
            }

            AuthenticationFlowRepresentation existingFlow = maybeFlow.get();
            if (hasAuthenticationFlowToBeUpdated(flowToImport, existingFlow)) {
                logger.debug("Updating builtin flow: {}", flowToImport.getAlias());
                updateBuiltInFlow(realmImport, flowToImport, existingFlow);
            }
        }
    }

    private void updateBuiltInFlow(
            RealmImport realmImport,
            AuthenticationFlowRepresentation topLevelFlowToImport,
            AuthenticationFlowRepresentation existingAuthenticationFlow
    ) {
        if (!existingAuthenticationFlow.isBuiltIn()) {
            throw new InvalidImportException(String.format(
                    "Unable to update flow '%s' in realm '%s': Change built-in flag is not possible",
                    topLevelFlowToImport.getAlias(), realmImport.getRealm()
            ));
        }
        AuthenticationFlowRepresentation patchedAuthenticationFlow = CloneUtil.patch(
                existingAuthenticationFlow, topLevelFlowToImport, "id"
        );

        authenticationFlowRepository.update(realmImport.getRealm(), patchedAuthenticationFlow);

        executionFlowsImportService.updateExecutionFlows(realmImport, topLevelFlowToImport);
    }

    /**
     * Deletes the top-level flow and all its executions and recreates them.
     */
    private void recreateTopLevelFlow(
            RealmImport realmImport,
            AuthenticationFlowRepresentation topLevelFlowToImport,
            AuthenticationFlowRepresentation existingAuthenticationFlow
    ) {
        validateAuthenticators(realmImport, topLevelFlowToImport);

        AuthenticationFlowRepresentation patchedAuthenticationFlow = CloneUtil.patch(
                existingAuthenticationFlow, topLevelFlowToImport, "id"
        );

        if (existingAuthenticationFlow.isBuiltIn()) {
            throw new InvalidImportException(String.format(
                    "Unable to recreate flow '%s' in realm '%s': Deletion or creation of built-in flows is not possible",
                    patchedAuthenticationFlow.getAlias(), realmImport.getRealm()
            ));
        }

        RealmImport previousState = getFlowState(realmImport.getRealm());

        UsedAuthenticationFlowWorkaroundFactory.UsedAuthenticationFlowWorkaround workaround = workaroundFactory.buildFor(realmImport);
        workaround.disableTopLevelFlowIfNeeded(topLevelFlowToImport.getAlias());

        final Map<String, Map<String, String>> overrides = workaround.removeFlowOverridesInClients(patchedAuthenticationFlow);

        try {
            authenticatorConfigImportService.deleteAuthenticationConfigs(realmImport, patchedAuthenticationFlow);
            authenticationFlowRepository.delete(realmImport.getRealm(), patchedAuthenticationFlow.getId());
            authenticationFlowRepository.createTopLevel(realmImport.getRealm(), patchedAuthenticationFlow);

            AuthenticationFlowRepresentation createdTopLevelFlow = authenticationFlowRepository.getByAlias(
                    realmImport.getRealm(), topLevelFlowToImport.getAlias()
            );
            executionFlowsImportService.createExecutionsAndExecutionFlows(realmImport, topLevelFlowToImport, createdTopLevelFlow);
        } catch (RuntimeException error) {
            restorePreviousFlow(previousState, topLevelFlowToImport.getAlias(), error);
            throw error;
        } finally {
            try {
                workaround.restoreClientOverrides(overrides);
            } catch (RuntimeException ex) {
                logger.warn(
                        "Could not restore client authentication flow overrides in realm '{}' after recreating flow '{}'",
                        realmImport.getRealm(),
                        topLevelFlowToImport.getAlias(),
                        ex
                );
            }

            try {
                workaround.resetFlowIfNeeded();
            } catch (RuntimeException ex) {
                logger.warn(
                        "Could not reset realm flow bindings in realm '{}' after recreating flow '{}'",
                        realmImport.getRealm(),
                        topLevelFlowToImport.getAlias(),
                        ex
                );
            }
        }
    }


    /**
     * The authentication flows and authenticator configs of the realm as they are now, in the form the import uses.
     */
    private RealmImport getFlowState(String realmName) {
        RealmRepresentation realmExport = realmRepository.partialExport(realmName, false, false);

        RealmImport flowState = new RealmImport();
        flowState.setRealm(realmName);
        flowState.setAuthenticatorConfig(realmExport.getAuthenticatorConfig());
        flowState.setAuthenticationFlowImports(realmExport.getAuthenticationFlows().stream()
                .map(flow -> CloneUtil.deepClone(flow, AuthenticationFlowImport.class))
                .toList());

        return flowState;
    }

    /**
     * Puts the flow back as it was before a failed recreation, so the realm, identity provider and client
     * bindings that are reset afterwards point to a working flow again. The flow keeps its id.
     */
    private void restorePreviousFlow(RealmImport previousState, String flowAlias, RuntimeException error) {
        String realmName = previousState.getRealm();
        logger.warn("Recreating flow '{}' in realm '{}' failed, restoring the previous flow", flowAlias, realmName);

        try {
            AuthenticationFlowRepresentation previousFlow = AuthenticationFlowUtil.getTopLevelFlows(previousState).stream()
                    .filter(flow -> Objects.equals(flow.getAlias(), flowAlias))
                    .findFirst()
                    .orElseThrow(() -> new ImportProcessingException("Previous state of flow '" + flowAlias + "' not found"));

            Optional<AuthenticationFlowRepresentation> partialFlow = authenticationFlowRepository.searchByAlias(realmName, flowAlias);
            if (partialFlow.isPresent()) {
                authenticatorConfigImportService.deleteAuthenticationConfigs(previousState, partialFlow.get());
                authenticationFlowRepository.delete(realmName, partialFlow.get().getId());
            }

            authenticationFlowRepository.createTopLevel(realmName, previousFlow);
            AuthenticationFlowRepresentation restoredFlow = authenticationFlowRepository.getByAlias(realmName, flowAlias);
            executionFlowsImportService.createExecutionsAndExecutionFlows(previousState, previousFlow, restoredFlow);
        } catch (RuntimeException restoreError) {
            error.addSuppressed(restoreError);
            logger.error("Could not restore flow '{}' in realm '{}'", flowAlias, realmName, restoreError);
        }
    }

    /**
     * The flow is deleted before it is recreated, so an execution Keycloak refuses would leave it
     * half built while the realm, identity providers and clients point to it again. Check every
     * authenticator of the flow and its sub-flows before anything is deleted.
     */
    private void validateAuthenticators(RealmImport realmImport, AuthenticationFlowRepresentation topLevelFlowToImport) {
        validateAuthenticators(realmImport, topLevelFlowToImport, topLevelFlowToImport, new HashMap<>());
    }

    @SuppressWarnings("deprecation")
    private void validateAuthenticators(
            RealmImport realmImport,
            AuthenticationFlowRepresentation topLevelFlowToImport,
            AuthenticationFlowRepresentation flow,
            Map<String, Set<String>> providerIdsByFlowType
    ) {
        if (flow.getAuthenticationExecutions() == null) {
            return;
        }

        for (AuthenticationExecutionExportRepresentation execution : flow.getAuthenticationExecutions()) {
            if (execution.isAutheticatorFlow()) {
                AuthenticationFlowRepresentation subFlow = AuthenticationFlowUtil.getSubFlow(realmImport, execution.getFlowAlias());
                AuthenticationFlowUtil.checkExecutionFlowAuthenticator(execution, subFlow);
                validateAuthenticators(realmImport, topLevelFlowToImport, subFlow, providerIdsByFlowType);
                continue;
            }

            Set<String> providerIds = providerIdsByFlowType.computeIfAbsent(flow.getProviderId(),
                    flowType -> authenticationFlowRepository.getAuthenticatorProviderIds(realmImport.getRealm(), flowType));

            if (!providerIds.contains(execution.getAuthenticator())) {
                throw new InvalidImportException(String.format(
                        "Unable to recreate flow '%s' in realm '%s': authenticator '%s' in flow '%s' is not available in Keycloak."
                                + " The existing flow is left unchanged.",
                        topLevelFlowToImport.getAlias(), realmImport.getRealm(), execution.getAuthenticator(), flow.getAlias()
                ));
            }
        }
    }

    /**
     * Returns true if the flow is referenced by an identity provider in the given realm,
     * either as first broker login flow or as post broker login flow.
     *
     * @param realmName the keycloak realm name
     * @param flowAlias the alias of the flow to check
     * @return true if the flow is referenced, false if not
     */

    private boolean isFlowReferencedByIdP(String realmName, String flowAlias) {
        List<IdentityProviderRepresentation> idps = identityProviderRepository.getAll(realmName);
        Optional<IdentityProviderRepresentation> match = idps.stream()
                .filter(idp ->
                        flowAlias.equals(idp.getFirstBrokerLoginFlowAlias())
                                || flowAlias.equals(idp.getPostBrokerLoginFlowAlias())
                ).findAny();
        return match.isPresent();
    }

    private boolean isFlowReferencedByRealmBindings(String realmName, String flowAlias) {
        RealmRepresentation realm = realmRepository.get(realmName);
        return flowAlias.equals(realm.getBrowserFlow())
                || flowAlias.equals(realm.getDirectGrantFlow())
                || flowAlias.equals(realm.getClientAuthenticationFlow())
                || flowAlias.equals(realm.getDockerAuthenticationFlow())
                || flowAlias.equals(realm.getRegistrationFlow())
                || flowAlias.equals(realm.getResetCredentialsFlow())
                || flowAlias.equals(getRealmFirstBrokerLoginFlow(realm));
    }

    /**
     * Gets the firstBrokerLoginFlow from a RealmRepresentation using reflection to
     * support Keycloak versions below 24.
     */
    private String getRealmFirstBrokerLoginFlow(RealmRepresentation realm) {
        try {
            return (String) RealmRepresentation.class.getMethod("getFirstBrokerLoginFlow").invoke(realm);
        } catch (NoSuchMethodException e) {
            // Method not available in Keycloak < 24
            return null;
        } catch (Exception e) {
            logger.warn("Failed to get realm firstBrokerLoginFlow: {}", e.getMessage());
            return null;
        }
    }

    private void deleteTopLevelFlowsMissingInImport(
            RealmImport realmImport,
            List<AuthenticationFlowRepresentation> importedTopLevelFlows
    ) {
        String realmName = realmImport.getRealm();
        List<AuthenticationFlowRepresentation> existingTopLevelFlows = authenticationFlowRepository.getTopLevelFlows(realmName)
                .stream().filter(flow -> !flow.isBuiltIn()).toList();

        Set<String> topLevelFlowsToImportAliases = importedTopLevelFlows.stream()
                .map(AuthenticationFlowRepresentation::getAlias)
                .collect(Collectors.toSet());

        for (AuthenticationFlowRepresentation existingTopLevelFlow : existingTopLevelFlows) {
            if (topLevelFlowsToImportAliases.contains(existingTopLevelFlow.getAlias())) {
                continue;
            }

            if (isTemporaryWorkaroundFlow(existingTopLevelFlow.getAlias())) {
                continue;
            }

            if (isFlowReferencedByRealmBindings(realmName, existingTopLevelFlow.getAlias())) {
                logger.warn(
                        "Cannot delete authentication flow '{}' in realm '{}' as it is referenced by realm flow bindings",
                        existingTopLevelFlow.getAlias(),
                        realmName
                );
                continue;
            }

            if (!isFlowReferencedByIdP(realmName, existingTopLevelFlow.getAlias())) {
                logger.debug("Delete authentication flow: {}", existingTopLevelFlow.getAlias());
                try {
                    authenticationFlowRepository.delete(realmName, existingTopLevelFlow.getId());
                } catch (RuntimeException ex) {
                    logger.warn(
                            "Could not delete authentication flow '{}' in realm '{}' (it may still be in use)",
                            existingTopLevelFlow.getAlias(),
                            realmName,
                            ex
                    );
                }
            } else {
                logger.warn("Cannot delete authentication flow '{}' as it is referenced by an identity provider", existingTopLevelFlow.getAlias());
            }
        }
    }

    private boolean isTemporaryWorkaroundFlow(String flowAlias) {
        return flowAlias != null && flowAlias.startsWith("TEMPORARY_CREATED_");
    }
}
