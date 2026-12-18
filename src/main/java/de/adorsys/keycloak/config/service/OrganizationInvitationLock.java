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
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import java.util.function.Supplier;

import static java.nio.charset.StandardCharsets.UTF_8;

@Component
public class OrganizationInvitationLock {

    private final Path directory;

    public OrganizationInvitationLock(@Value("${organization-lock.directory:"
            + "${java.io.tmpdir}/keycloak-config-cli-organization-locks}") String directory) {
        this.directory = Path.of(directory);
    }

    synchronized <T> T withLock(String organizationId, Supplier<T> operation) {
        String filename = UUID.nameUUIDFromBytes(organizationId.getBytes(UTF_8)) + ".lock";
        Path lockFile = directory.resolve(filename);
        try {
            Files.createDirectories(directory);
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
}
