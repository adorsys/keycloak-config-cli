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

import org.apache.commons.lang3.StringUtils;

import java.net.URI;
import java.util.Set;

import jakarta.ws.rs.client.ClientRequestContext;
import jakarta.ws.rs.client.ClientRequestFilter;
import jakarta.ws.rs.client.ClientResponseContext;
import jakarta.ws.rs.client.ClientResponseFilter;

/**
 * Reports every write request to the Keycloak Admin API to the {@link ImportReport}, once Keycloak has answered it.
 * Only the method, the path and the status are used. Bodies and headers never reach the report.
 */
public final class ImportReportFilter implements ClientRequestFilter, ClientResponseFilter {
    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final String REQUEST_PROPERTY = ImportReportFilter.class.getName();

    private final ImportReport report;
    private final String adminPath;

    public ImportReportFilter(String serverUrl, ImportReport report) {
        this.report = report;
        this.adminPath = StringUtils.stripEnd(URI.create(serverUrl).getRawPath(), "/") + "/admin/realms";
    }

    @Override
    public void filter(ClientRequestContext request) {
        String path = request.getUri().getRawPath();
        if (READ_METHODS.contains(request.getMethod())
                || !(path.equals(adminPath) || path.startsWith(adminPath + "/"))
                || path.endsWith("/partial-export")) {
            return;
        }

        AdminWrite write = AdminWrite.of(request.getMethod(), StringUtils.strip(path.substring(adminPath.length()), "/"));
        request.setProperty(REQUEST_PROPERTY, report.requestSent(write));
    }

    @Override
    public void filter(ClientRequestContext request, ClientResponseContext response) {
        if (request.getProperty(REQUEST_PROPERTY) instanceof ImportReport.Request sent) {
            report.requestAnswered(sent, response.getStatus(), response.getLocation());
        }
    }
}
