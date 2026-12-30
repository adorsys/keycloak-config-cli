import re
import subprocess
import sys
import unittest
from pathlib import Path
import xml.etree.ElementTree as ET

from select_compatibility_profile import select


ROOT = Path(__file__).resolve().parents[2]
RESTEASY = "-Dresteasy.version=4.7.7.Final"
# Expected mappings, not inputs to the selector.
MATRIX = {
    "21.1.2": ("21.1.2", "-Ppre-keycloak22"),
    "22.0.4": ("22.0.4", "-Ppre-keycloak23"),
    "23.0.7": ("23.0.7", "-Ppre-keycloak26"),
    "24.0.5": ("24.0.5", "-Ppre-keycloak26"),
    "25.0.1": ("25.0.1", "-Ppre-keycloak26"),
    "26.0.5": ("26.0.2", "-Ppre-keycloak26-4"),
    "26.1.0": ("26.0.4", "-Ppre-keycloak26-4"),
    "26.5.5": ("26.0.8", "-Ppre-keycloak26-7"),
    "26.6.2": ("26.0.8", "-Ppre-keycloak26-7"),
    "26.7.4": ("26.0.13", ""),
    "26.8.3": ("26.0.13", ""),
}


class CompatibilityProfileTest(unittest.TestCase):
    def test_numeric_boundaries(self):
        cases = {
            "21.99.99": ("-Ppre-keycloak22", RESTEASY),
            "22.0.0": ("-Ppre-keycloak23", ""),
            "22.99.99": ("-Ppre-keycloak23", ""),
            "23.0.0": ("-Ppre-keycloak26", ""),
            "25.99.99": ("-Ppre-keycloak26", ""),
            "26.0.0": ("-Ppre-keycloak26-4", ""),
            "26.3.99": ("-Ppre-keycloak26-4", ""),
            "26.4.0": ("-Ppre-keycloak26-7", ""),
            "26.6.99": ("-Ppre-keycloak26-7", ""),
            "26.7.0": ("", ""),
            "26.10.0": ("", ""),  # Synthetic case, not a supported matrix entry.
            "27.0.0": ("", ""),
        }
        for version, expected in cases.items():
            with self.subTest(version=version):
                self.assertEqual(select(version), expected)

    def test_current_matrix(self):
        ci = (ROOT / ".github/workflows/ci.yaml").read_text(encoding="utf-8")
        rows = re.findall(r"(?m)^ +-[ ]+KEYCLOAK_VERSION: ([0-9.]+)\n((?: +[A-Z_]+: [^\n]+\n)+)", ci)
        actual = {}
        for version, fields in rows:
            client = re.search(r"(?m)^ +KEYCLOAK_CLIENT_VERSION: ([0-9.]+)$", fields)
            self.assertIsNotNone(client, version)
            self.assertNotIn(version, actual)
            profile, resteasy = select(version)
            self.assertEqual(resteasy, RESTEASY if version == "21.1.2" else "", version)
            actual[version] = (client.group(1), profile)
        self.assertEqual(actual, MATRIX)
        # Match the version discovery used by the documentation drift checker.
        self.assertEqual(set(re.findall(r"KEYCLOAK_VERSION:\s*['\"]?([0-9]+(?:\.[0-9]+)+)", ci)), set(MATRIX))

    def test_passkey_exclusions(self):
        ns = {"m": "http://maven.apache.org/POM/4.0.0"}
        pom = ET.parse(ROOT / "pom.xml").getroot()
        profiles = {p.findtext("m:id", namespaces=ns): p for p in pom.findall("m:profiles/m:profile", ns)}

        def excludes_passkeys(element):
            return any("ImportRealmWithPasskeyPropertiesIT.java" in (e.text or "")
                       for e in element.findall(".//m:testExcludes/m:exclude", ns))

        self.assertFalse(excludes_passkeys(pom.find("m:build", ns)))
        self.assertFalse(excludes_passkeys(profiles["coverage"]))
        for version in (*MATRIX, "26.10.0"):
            with self.subTest(version=version):
                profile, _ = select(version)
                excluded = bool(profile) and excludes_passkeys(profiles[profile.removeprefix("-P")])
                self.assertEqual(excluded, tuple(map(int, version.split("."))) < (26, 7, 0))

    def test_environment_output(self):
        script = Path(__file__).with_name("select_compatibility_profile.py")
        for version, expected in (("21.1.2", f"COMPATIBILITY_PROFILE=-Ppre-keycloak22\nADJUSTED_RESTEASY_VERSION={RESTEASY}\n"),
                                  ("26.10.0", "COMPATIBILITY_PROFILE=\nADJUSTED_RESTEASY_VERSION=\n")):
            with self.subTest(version=version):
                self.assertEqual(subprocess.check_output([sys.executable, str(script), version], text=True), expected)

    def test_invalid_version(self):
        for version in ("", "26.7", "26.x.0", "26.7.0-SNAPSHOT"):
            with self.subTest(version=version):
                with self.assertRaises(ValueError):
                    select(version)


if __name__ == "__main__":
    unittest.main()
