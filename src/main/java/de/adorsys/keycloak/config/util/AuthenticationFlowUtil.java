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

package de.adorsys.keycloak.config.util;

import de.adorsys.keycloak.config.exception.ImportProcessingException;
import de.adorsys.keycloak.config.exception.InvalidImportException;
import de.adorsys.keycloak.config.model.RealmImport;
import org.keycloak.representations.idm.AbstractAuthenticationExecutionRepresentation;
import org.keycloak.representations.idm.AuthenticationExecutionExportRepresentation;
import org.keycloak.representations.idm.AuthenticationFlowRepresentation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class AuthenticationFlowUtil {
    private AuthenticationFlowUtil() {
    }

    public static AuthenticationFlowRepresentation getSubFlow(
            RealmImport realmImport,
            String alias
    ) {
        Optional<AuthenticationFlowRepresentation> maybeSubFlow = tryToGetSubFlow(realmImport, alias);

        if (maybeSubFlow.isEmpty()) {
            throw new ImportProcessingException("Non-toplevel flow not found: " + alias);
        }

        return maybeSubFlow.get();
    }

    /**
     * An execution that creates a sub-flow can only name an authenticator if the sub-flow is a form flow.
     */
    public static void checkExecutionFlowAuthenticator(
            AuthenticationExecutionExportRepresentation executionFlow,
            AuthenticationFlowRepresentation subFlow
    ) {
        if (!Objects.equals(executionFlow.getAuthenticator(), null) && !Objects.equals(subFlow.getProviderId(), "form-flow")) {
            throw new InvalidImportException(String.format(
                    "Execution property authenticator '%s' can be only set if the sub-flow '%s' type is 'form-flow'.",
                    executionFlow.getAuthenticator(), subFlow.getAlias()
            ));
        }
    }

    private static Optional<AuthenticationFlowRepresentation> tryToGetSubFlow(
            RealmImport realmImport,
            String alias
    ) {
        return getSubFlows(realmImport)
                .stream()
                .filter(f -> Objects.equals(f.getAlias(), alias))
                .findFirst();
    }

    private static List<AuthenticationFlowRepresentation> getSubFlows(RealmImport realmImport) {
        return realmImport.getAuthenticationFlows().stream()
                .filter(f -> !f.isTopLevel())
                .toList();
    }

    public static List<AuthenticationFlowRepresentation> getTopLevelFlows(RealmImport realmImport) {
        return realmImport.getAuthenticationFlows().stream()
                .filter(AuthenticationFlowRepresentation::isTopLevel)
                .toList();
    }


    @SuppressWarnings("deprecation")
    public static List<AuthenticationFlowRepresentation> getSubFlowsForTopLevelFlow(
            RealmImport realmImport,
            AuthenticationFlowRepresentation topLevelFlow
    ) {
        return topLevelFlow.getAuthenticationExecutions()
                .stream()
                .filter(AbstractAuthenticationExecutionRepresentation::isAutheticatorFlow)
                .map(AuthenticationExecutionExportRepresentation::getFlowAlias)
                .map(alias -> getSubFlow(realmImport, alias))
                .toList();
    }
}
