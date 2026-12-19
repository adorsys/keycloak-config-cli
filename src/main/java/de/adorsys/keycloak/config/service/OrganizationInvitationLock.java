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

package de.adorsys.keycloak.config.service;

import de.adorsys.keycloak.config.exception.ImportProcessingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;
import java.util.UUID;
import java.util.function.Supplier;

import static java.nio.charset.StandardCharsets.UTF_8;

@Component
public class OrganizationInvitationLock {

    private static final String DEFAULT_DIRECTORY_NAME = "keycloak-config-cli-organization-locks";

    private final Path temporaryDirectory = Path.of(System.getProperty("java.io.tmpdir"));
    private final Path directory;
    private final boolean defaultDirectory;

    public OrganizationInvitationLock(@Value("${organization-lock.directory:}") String directory) {
        this.defaultDirectory = directory == null || directory.isBlank();
        this.directory = defaultDirectory
                ? temporaryDirectory.resolve(DEFAULT_DIRECTORY_NAME)
                : Path.of(directory);
    }

    synchronized <T> T withLock(String organizationId, Supplier<T> operation) {
        String filename = UUID.nameUUIDFromBytes(organizationId.getBytes(UTF_8)) + ".lock";
        Path lockFile = directory.resolve(filename);
        try {
            prepareDirectory();
            // Keep the file so that every process locks the same inode, including waiters.
            try (var channel = FileChannel.open(lockFile, StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
                var lock = channel.lock();
                try {
                    return operation.get();
                } finally {
                    lock.release();
                }
            }
        } catch (IOException error) {
            throw new ImportProcessingException("Unable to lock organization '" + organizationId
                    + "' in directory '" + directory + "'", error);
        }
    }

    // A configured directory is the operator's choice, for example a shared volume owned by a group.
    // The default lives in the shared temporary directory, so another local user could create it first
    // and hold the locks: create it owner-only and refuse it unless the current user owns it.
    private void prepareDirectory() throws IOException {
        if (!defaultDirectory) {
            Files.createDirectories(directory);
            return;
        }
        boolean posix = Files.getFileStore(temporaryDirectory).supportsFileAttributeView(PosixFileAttributeView.class);
        try {
            if (posix) {
                Files.createDirectory(directory, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
            } else {
                Files.createDirectory(directory);
            }
        } catch (FileAlreadyExistsException ignored) {
            // Verified below.
        }
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("'" + directory + "' is not a directory");
        }
        if (posix && !Files.getOwner(directory, LinkOption.NOFOLLOW_LINKS).equals(currentUser())) {
            throw new IOException("'" + directory + "' is owned by another user; set ORGANIZATION_LOCK_DIRECTORY"
                    + " to a directory owned by the user running keycloak-config-cli");
        }
    }

    private UserPrincipal currentUser() throws IOException {
        Path probe = Files.createTempFile(temporaryDirectory, "keycloak-config-cli-owner", ".tmp");
        try {
            return Files.getOwner(probe);
        } finally {
            Files.deleteIfExists(probe);
        }
    }
}
