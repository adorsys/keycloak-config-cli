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

package de.adorsys.keycloak.config.model;

import java.util.Locale;

import jakarta.validation.constraints.Email;

public record OrganizationInvitationRequest(
        @Email String email,
        String firstName,
        String lastName,
        String clientId,
        ExistingInvitationPolicy existing,
        ExpiredInvitationPolicy expired
) {
    public OrganizationInvitationRequest {
        if (email != null) {
            email = email.trim().toLowerCase(Locale.ROOT);
        }
    }

    public ExistingInvitationPolicy effectiveExistingPolicy() {
        return existing == null ? ExistingInvitationPolicy.SKIP : existing;
    }

    public ExpiredInvitationPolicy effectiveExpiredPolicy() {
        return expired == null ? ExpiredInvitationPolicy.SKIP : expired;
    }

    public enum ExistingInvitationPolicy {
        SKIP
    }

    public enum ExpiredInvitationPolicy {
        SKIP
    }
}
