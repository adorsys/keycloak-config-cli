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

package de.adorsys.keycloak.config.service.report;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The JSON document written by {@link ImportReport}. Its format is described in docs/IMPORT_REPORT.md. Increase
 * {@link #FORMAT_VERSION} when existing fields change their name or meaning.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record ImportReportDocument(
        int formatVersion,
        Result result,
        String startedAt,
        String finishedAt,
        Counts summary,
        List<Realm> realms
) {
    static final int FORMAT_VERSION = 1;

    enum Result {
        SUCCESS, FAILED;

        @JsonValue
        String toJson() {
            return ImportReportDocument.toJson(this);
        }
    }

    enum RealmResult {
        CHANGED, UNCHANGED, SKIPPED, FAILED, NOT_STARTED;

        @JsonValue
        String toJson() {
            return ImportReportDocument.toJson(this);
        }
    }

    /**
     * @param skipReason only set for skipped realms
     * @param failedStage only set for failed realms
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Realm(
            String realm,
            String source,
            RealmResult result,
            String skipReason,
            String failedStage,
            Map<String, Counts> resources
    ) {
    }

    record Counts(int created, int updated, int deleted, int failed) {
        Counts plus(Counts other) {
            return new Counts(created + other.created, updated + other.updated, deleted + other.deleted, failed + other.failed);
        }
    }

    private static String toJson(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
