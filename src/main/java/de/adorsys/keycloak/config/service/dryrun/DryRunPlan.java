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

package de.adorsys.keycloak.config.service.dryrun;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Collects the changes that would be applied to Keycloak while running in dry-run mode
 * ({@code import.dry-run=true}). No changes are performed against Keycloak; instead each
 * blocked write request is recorded here and summarized at the end of the run.
 */
@Component
@ConditionalOnProperty(prefix = "run", name = "operation", havingValue = "IMPORT", matchIfMissing = true)
public class DryRunPlan {
    private static final Logger logger = LoggerFactory.getLogger(DryRunPlan.class);

    private final List<PlannedChange> changes = Collections.synchronizedList(new ArrayList<>());
    private final Set<String> changedRealms = ConcurrentHashMap.newKeySet();
    private final Set<String> realmsWithCreates = ConcurrentHashMap.newKeySet();
    private final Set<PlannedClient> plannedClients = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean incomplete = new AtomicBoolean();

    public void record(ChangeType type, String realm, String resource, String detail) {
        changes.add(new PlannedChange(type, realm, resource, detail));
        if (realm != null) {
            changedRealms.add(realm);
            if (type == ChangeType.CREATE) {
                realmsWithCreates.add(realm);
            }
        }
        if (type == ChangeType.CREATE && "clients".equals(resource) && detail != null && detail.startsWith("clientId=")) {
            plannedClients.add(new PlannedClient(realm, detail.substring("clientId=".length())));
        }
    }

    public List<PlannedChange> getChanges() {
        synchronized (changes) {
            return List.copyOf(changes);
        }
    }

    public boolean isEmpty() {
        return changes.isEmpty();
    }

    public void clear() {
        changes.clear();
        changedRealms.clear();
        realmsWithCreates.clear();
        plannedClients.clear();
        incomplete.set(false);
    }

    public boolean hasCreationInRealm(String realm) {
        return realmsWithCreates.contains(realm);
    }

    public boolean hasChangesInRealm(String realm) {
        return changedRealms.contains(realm);
    }

    public void markRepeatedRealm(String realm) {
        incomplete.set(true);
        logger.warn("Dry-run: additional configuration for realm '{}' was read without replaying earlier planned changes.", realm);
    }

    public boolean hasClientCreation(String realm, String clientId) {
        return plannedClients.contains(new PlannedClient(realm, clientId));
    }

    private record PlannedClient(String realm, String clientId) {
    }

    public void markIncomplete(String realm, String stage) {
        incomplete.set(true);
        logger.warn("Dry-run: could not fully plan {} in realm '{}' because it needs resources that were not created.",
                stage, realm);
    }

    public boolean isIncomplete() {
        return incomplete.get();
    }

    public void logSummary(boolean failed) {
        List<PlannedChange> plannedChanges = getChanges();
        if (failed || isIncomplete()) {
            logger.warn("Dry-run plan is incomplete. Review the errors or unresolved dependencies before applying.");
        }

        if (plannedChanges.isEmpty()) {
            if (!failed && !isIncomplete()) {
                logger.info("Dry-run: no changes. The imported configuration matches the current state.");
            }
            return;
        }

        logger.info("Dry-run: planned changes");
        long creates = 0;
        long updates = 0;
        long deletes = 0;
        for (PlannedChange change : plannedChanges) {
            switch (change.getType()) {
                case CREATE -> creates++;
                case UPDATE -> updates++;
                case DELETE -> deletes++;
                default -> throw new IllegalStateException("Unknown change type: " + change.getType());
            }
            logger.info("  {}", change);
        }
        logger.info("Dry-run plan: {} to create, {} to update, {} to delete. No changes were applied.",
                creates, updates, deletes);
    }

    public enum ChangeType {
        CREATE("+"), UPDATE("~"), DELETE("-");

        private final String symbol;

        ChangeType(String symbol) {
            this.symbol = symbol;
        }

        public String getSymbol() {
            return symbol;
        }
    }

    public static final class PlannedChange {
        private final ChangeType type;
        private final String realm;
        private final String resource;
        private final String detail;

        PlannedChange(ChangeType type, String realm, String resource, String detail) {
            this.type = type;
            this.realm = realm;
            this.resource = resource;
            this.detail = detail;
        }

        public ChangeType getType() {
            return type;
        }

        public String getRealm() {
            return realm;
        }

        public String getResource() {
            return resource;
        }

        public String getDetail() {
            return detail;
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            if (realm != null) {
                sb.append("realm '").append(safeLabel(realm)).append("': ");
            }
            sb.append(type.getSymbol()).append(' ').append(type).append(' ').append(resource);
            if (detail != null) {
                sb.append(" (").append(safeLabel(detail)).append(')');
            }
            return sb.toString();
        }

        private static String safeLabel(String value) {
            return value.replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]", " ");
        }
    }
}
