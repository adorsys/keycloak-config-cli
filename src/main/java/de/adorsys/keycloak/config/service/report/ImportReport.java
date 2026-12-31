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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import de.adorsys.keycloak.config.exception.InvalidImportException;
import de.adorsys.keycloak.config.model.RealmImport;
import de.adorsys.keycloak.config.properties.ImportConfigProperties;
import de.adorsys.keycloak.config.service.report.ImportReportDocument.Counts;
import de.adorsys.keycloak.config.service.report.ImportReportDocument.RealmResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Collects what a realm import changed in Keycloak and writes it as JSON to {@code import.report.file}. Without that
 * property nothing is collected.
 *
 * <p>Realms are imported one after another, but the resources of a realm can be imported in parallel.
 */
@Component
@ConditionalOnProperty(prefix = "run", name = "operation", havingValue = "IMPORT", matchIfMissing = true)
public class ImportReport {
    private static final Logger logger = LoggerFactory.getLogger(ImportReport.class);
    private static final String FIRST_STAGE = "realm";

    private final Path file;
    private final boolean dryRun;

    private final List<RealmEntry> realms = new ArrayList<>();
    private Instant startedAt;
    private RealmEntry current;
    private boolean ignoreChanges;

    @Autowired
    public ImportReport(ImportConfigProperties properties) {
        this.file = properties.getReport().getFile();
        this.dryRun = properties.isDryRun();
    }

    public boolean isEnabled() {
        return file != null;
    }

    /**
     * Removes the report of an earlier run, and fails before anything is imported if no report can be written.
     */
    public synchronized void prepare() {
        if (!isEnabled()) {
            return;
        }
        if (dryRun) {
            throw new InvalidImportException("import.report.file reports applied changes and cannot be used in a dry run");
        }

        realms.clear();
        current = null;
        startedAt = null;
        if (Files.isDirectory(file)) {
            throw new InvalidImportException("Cannot write the import report to '" + file + "': it is a directory");
        }
        try {
            Files.createDirectories(directory());
            Files.deleteIfExists(file);
            Files.writeString(temporaryFile(), "");
            Files.delete(temporaryFile());
        } catch (IOException error) {
            throw new InvalidImportException("Cannot write the import report to '" + file + "': " + error, error);
        }
        startedAt = now();
    }

    /**
     * Sets the realms to import, so the report also lists those that a failed import did not reach.
     */
    public synchronized void setRealms(List<RealmImport> realmImports) {
        if (isEnabled()) {
            realmImports.forEach(realmImport -> realms.add(new RealmEntry(realmImport)));
        }
    }

    public synchronized void startRealm(RealmImport realmImport) {
        if (isEnabled()) {
            current = realms.stream().filter(entry -> entry.realmImport == realmImport).findFirst().orElseThrow();
            current.result = null;
            startStage(FIRST_STAGE);
        }
    }

    public synchronized void startStage(String stage) {
        if (current != null) {
            current.stage = stage;
            // The stage before was successful, so the import handled what Keycloak refused, such as existing memberships
            current.unsuccessful.clear();
        }
    }

    /** The checksum of the realm is unchanged, so its resources were not compared with Keycloak. */
    public synchronized void skipRealm() {
        if (current != null) {
            current.result = RealmResult.SKIPPED;
        }
    }

    public synchronized void finishRealm() {
        if (current != null) {
            if (current.result == null) {
                current.result = current.changes.isEmpty() ? RealmResult.UNCHANGED : RealmResult.CHANGED;
            }
            current.unsuccessful.clear();
            current = null;
        }
    }

    /**
     * Runs a realm update that does not change the configuration: it repeats the values Keycloak already has, or
     * stores the checksum and remote state of keycloak-config-cli.
     */
    public void ignoreChanges(Runnable update) {
        setIgnoreChanges(true);
        try {
            update.run();
        } finally {
            setIgnoreChanges(false);
        }
    }

    private synchronized void setIgnoreChanges(boolean ignore) {
        ignoreChanges = ignore;
    }

    synchronized Request requestSent(AdminWrite write) {
        Request request = new Request(write);
        if (current != null) {
            // Failed until Keycloak confirms it. If the connection breaks, no answer arrives.
            current.unsuccessful.add(request);
        }
        return request;
    }

    synchronized void requestAnswered(Request request, int status, URI location) {
        if (current == null || status >= 400) {
            return;
        }
        current.unsuccessful.remove(request);
        if (!ignoreChanges) {
            current.apply(request.write.withResponse(status, location));
        }
    }

    /**
     * Writes the report.
     *
     * @return {@code false} if the report could not be written
     */
    public synchronized boolean write(boolean failed) {
        if (startedAt == null) {
            return true;
        }

        if (current != null) {
            current.result = RealmResult.FAILED;
        }
        boolean incomplete = realms.stream()
                .anyMatch(realm -> realm.result == RealmResult.FAILED || realm.result == RealmResult.NOT_STARTED);
        List<ImportReportDocument.Realm> realmReports = realms.stream().map(RealmEntry::toDocument).toList();
        Counts summary = realmReports.stream()
                .flatMap(realm -> realm.resources().values().stream())
                .reduce(new Counts(0, 0, 0, 0), Counts::plus);
        var document = new ImportReportDocument(
                ImportReportDocument.FORMAT_VERSION,
                failed || incomplete ? ImportReportDocument.Result.FAILED : ImportReportDocument.Result.SUCCESS,
                startedAt.toString(),
                now().toString(),
                summary,
                realmReports);

        try {
            // Move the complete file into place, so nobody reads a partial report
            new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValue(temporaryFile().toFile(), document);
            Files.move(temporaryFile(), file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException error) {
            logger.error("Cannot write the import report to '{}': {}", file, error.toString());
            return false;
        }
        logger.info("Wrote the import report to '{}'", file);
        return true;
    }

    private Path directory() {
        return file.toAbsolutePath().getParent();
    }

    // Not Files.createTempFile, which makes the report unreadable for other users, such as the CI runner
    private Path temporaryFile() {
        return directory().resolve(file.getFileName() + ".tmp");
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }

    static final class Request {
        private final AdminWrite write;

        private Request(AdminWrite write) {
            this.write = write;
        }
    }

    private record ResourceKey(String type, String parent, Object id) {
    }

    private static final class RealmEntry {
        private final RealmImport realmImport;
        private final Map<ResourceKey, AdminWrite.Action> changes = new HashMap<>();
        private final List<Request> unsuccessful = new ArrayList<>();
        private RealmResult result = RealmResult.NOT_STARTED;
        private String stage;

        private RealmEntry(RealmImport realmImport) {
            this.realmImport = realmImport;
        }

        /** An import can write a resource several times. Only count how the resource differs in the end. */
        private void apply(AdminWrite write) {
            // Without an id it is a resource of its own
            Object id = write.id() == null ? new Object() : write.id();
            ResourceKey key = new ResourceKey(write.type(), write.parent(), id);
            AdminWrite.Action before = changes.get(key);
            switch (write.action()) {
                case CREATE -> changes.put(key, before == AdminWrite.Action.DELETE ? AdminWrite.Action.UPDATE : AdminWrite.Action.CREATE);
                case DELETE -> {
                    if (before == AdminWrite.Action.CREATE) {
                        changes.remove(key);
                    } else {
                        changes.put(key, AdminWrite.Action.DELETE);
                    }
                }
                case UPDATE -> changes.putIfAbsent(key, AdminWrite.Action.UPDATE);
                default -> logger.trace("Counted with another request: {}", write.type());
            }
        }

        private ImportReportDocument.Realm toDocument() {
            Map<String, Counts> resources = new TreeMap<>();
            changes.forEach((key, action) -> resources.merge(key.type(), switch (action) {
                case CREATE -> new Counts(1, 0, 0, 0);
                case UPDATE -> new Counts(0, 1, 0, 0);
                default -> new Counts(0, 0, 1, 0);
            }, Counts::plus));
            boolean failed = result == RealmResult.FAILED;
            if (failed) {
                unsuccessful.forEach(request -> resources.merge(
                        request.write.type(), new Counts(0, 0, 0, 1), Counts::plus));
            }
            return new ImportReportDocument.Realm(
                    realmImport.getRealm(),
                    withoutCredentials(realmImport.getSource()),
                    result,
                    result == RealmResult.SKIPPED ? "checksum-unchanged" : null,
                    failed ? stage : null,
                    resources);
        }

        /** Import files can be read from a URL with a password or an access token. */
        private static String withoutCredentials(String source) {
            return source == null ? null : source.replaceAll("[?#].*", "").replaceAll("//[^/]*@", "//");
        }
    }
}
