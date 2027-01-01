import contextlib
import io
import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest import mock

import packaged_cli_check
from packaged_cli_check import CheckFailed, check_client, main, pom_property

URI = "https://app.example.com/*"


class PackagedCliCheckTest(unittest.TestCase):
    def test_accepts_the_expected_client(self):
        check_client([{"redirectUris": [URI]}], URI)

    def test_rejects_a_wrong_setting_and_a_missing_or_duplicated_client(self):
        for clients in ([{"redirectUris": ["https://other.example.com/*"]}], [], [{"redirectUris": [URI]}] * 2):
            with self.subTest(clients=clients), self.assertRaises(CheckFailed):
                check_client(clients, URI)

    def test_reads_the_versions_of_the_build(self):
        self.assertRegex(pom_property("keycloak.version"), r"^\d+\.\d+\.\d+$")
        with self.assertRaises(CheckFailed):
            pom_property("no.such.property")

    def test_reports_the_failed_stage_of_a_missing_jar(self):
        with TemporaryDirectory() as root:
            summary = Path(root, "summary.md")
            with mock.patch.dict(os.environ, {"GITHUB_STEP_SUMMARY": str(summary)}), \
                    mock.patch.object(packaged_cli_check, "start_container") as start, \
                    contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(1, main(["--jar", str(Path(root, "missing.jar"))]))
            start.assert_not_called()
            self.assertIn("| Failed stage | find the JAR |", summary.read_text())


if __name__ == "__main__":
    unittest.main()
