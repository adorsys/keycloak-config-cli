/*-
 * ---license-start
 * keycloak-config-cli
 * ---
 * Copyright (C) 2017 - 2025 adorsys GmbH & Co. KG @ https://adorsys.com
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

import org.junit.jupiter.api.Test;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

@ContextConfiguration()
@TestPropertySource(properties = {
        "import.behaviors.checksum-with-cache-key=true",
        "import.behaviors.checksum-changed=continue"
})
public class DefaultChecksumKeyIT extends AbstractChecksumServiceIT {

    @Test
    void hasToBeUpdated_with_single_file() throws Exception {
        var original = importAndVerifyChecksum("00_create_simple-realm.json",
                "6292be0628c50ff8fc02bd4092f48a731133e4802e158e7bc2ba174524b4ccf1");

        verifyHasToBeUpdated(original, false);
        verifyHasToBeUpdated(changedContentsOf(original), true);
    }

    @Test
    void hasToBeUpdated_with_multiple_files() throws Exception {
        var original = importAndVerifyChecksum("00_create_simple-realm.json",
                "6292be0628c50ff8fc02bd4092f48a731133e4802e158e7bc2ba174524b4ccf1");
        var update = importAndVerifyChecksum("01_update_login-theme_to_simple-realm.json",
                "4ac94d3adb91122979e80816a8a355a01f9c7c90a25b6b529bf2a572e1158b1c");

        verifyHasToBeUpdated(original, true);
        verifyHasToBeUpdated(update, false);
    }

    @Test
    void hasToBeUpdated_with_multi_document() {
        verifyMultiDocumentImport();
    }

    @Test
    void hasToBeUpdated_with_same_filenames() {
        var realmImports = importFromLocation("classpath:import-files/import/same-names/**/*.yaml");
        realmImports.subList(0, realmImports.size() - 1).forEach(realmImport -> verifyHasToBeUpdated(realmImport, true));
        verifyHasToBeUpdated(realmImports.get(realmImports.size() - 1), false);
    }
}
