import json
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
import unittest

from packaging_parity import Jar, Keycloak, ParityError, check, compare, declared_jars, flatten, run_import

ROOT = Path(__file__).resolve().parents[2]
# stands in for the CLI: stores the file, or fails like the CLI does
CLI = """
import json, os, pathlib, sys
content = pathlib.Path(sys.argv[1], "realm.json").read_text()
for name in ("PARITY_REALM", "PARITY_HOST"):
    content = content.replace(f"$(env:{name})", os.environ[name])
if "$${javascript:" in content:
    if sys.argv[2] != "True":
        sys.exit("JavaScript evaluation requires the standard JAR.")
    content = content.replace('"$${javascript: 7 * 60}"', "420")
realm = json.loads(content)
if "noSuchField" in realm:
    sys.exit("Unrecognized field noSuchField")
realm["accessTokenLifespan"] += int(sys.argv[3])
pathlib.Path(sys.argv[4], realm["realm"]).write_text(json.dumps(realm))
"""


class FakeKeycloak(Keycloak):
    """Reads what the fake CLI stored."""

    def __init__(self, directory):
        super().__init__("http://localhost", "password")
        self.directory = directory
        self.new_ids = False

    def state(self, realm):
        content = json.loads(Path(self.directory, realm).read_text().replace(realm, "<realm>"))
        content = {"realm": {"accessTokenLifespan": content["accessTokenLifespan"]},
                   "clients": {client["clientId"]: client for client in content["clients"]}}
        ids = {"client parity-client": str(Path(self.directory, realm).stat().st_mtime_ns) if self.new_ids else "id"}
        return flatten(content), ids

    def remove(self, realm):
        Path(self.directory, realm).unlink(missing_ok=True)


class FakeCli:
    keycloak_url = "http://localhost"

    def __init__(self, name, directory, javascript=True, offset=0):
        self.name, self.directory, self.javascript, self.offset = name, directory, javascript, offset

    def command(self, files, environment):
        return [sys.executable, "-c", CLI, files, str(self.javascript), str(self.offset), self.directory]


class PackagingParityTest(unittest.TestCase):
    def setUp(self):
        self.temporary = TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)
        self.directory = self.temporary.name
        self.keycloak = FakeKeycloak(self.directory)
        self.lines = []

    def check(self, *variants):
        check([FakeCli("standard JAR", self.directory), *variants], self.keycloak, self.lines.append)

    def test_passes_when_all_variants_store_the_same(self):
        self.check(FakeCli("slim JAR", self.directory, javascript=False), FakeCli("Docker image", self.directory))
        self.assertIn("JavaScript: refused by slim JAR, as documented", self.lines)
        self.assertEqual([], list(Path(self.directory).iterdir()))

    def test_names_the_variant_and_the_field(self):
        with self.assertRaisesRegex(ParityError, "create: Docker image differs in realm.accessTokenLifespan: expected 300, found 301"):
            self.check(FakeCli("Docker image", self.directory, offset=1))

    def test_fails_when_an_import_replaces_a_client(self):
        self.keycloak.new_ids = True
        with self.assertRaisesRegex(ParityError, "repeat: standard JAR replaced client parity-client"):
            self.check()

    def test_fails_on_a_wrong_exit_code(self):
        variant = FakeCli("Docker image", self.directory)
        with self.assertRaisesRegex(ParityError, "Docker image: exit code 0, expected 1"):
            run_import(variant, self.keycloak, "realm", {"realm": "realm", "accessTokenLifespan": 1}, succeeds=False)

    def test_reports_missing_values(self):
        with self.assertRaisesRegex(ParityError, "groups.first.name: expected 'first', found 'nothing'"):
            compare("create", flatten({"groups": {"first": {"id": "1", "name": "first"}}}), {}, "slim JAR")

    def test_finds_the_declared_jars(self):
        self.assertEqual(["", "-slim"], declared_jars((ROOT / "pom.xml").read_text(encoding="utf-8")))
        with self.assertRaisesRegex(ParityError, "missing.jar is missing"):
            Jar("slim JAR", Path(self.directory, "missing.jar"), "http://localhost")


if __name__ == "__main__":
    unittest.main()
