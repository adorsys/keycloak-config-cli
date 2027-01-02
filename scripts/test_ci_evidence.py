import json
import tempfile
import unittest
from datetime import datetime, timezone
from pathlib import Path

from ci_evidence import EvidenceError, collect, matrix, parse_checks, refresh, render

SHA = "0123456789abcdef0123456789abcdef01234567"
NOW = datetime(2027, 1, 2, tzinfo=timezone.utc)
SUITE = "de.adorsys.keycloak.config.service."
WORKFLOW = """
      matrix:
        env:
          - KEYCLOAK_VERSION: 25.0.1
            CHECK_FAILSAFE: true
            KEYCLOAK_CLIENT_VERSION: 25.0.1
          - KEYCLOAK_VERSION: 26.1.0
            KEYCLOAK_CLIENT_VERSION: 26.0.4
          - KEYCLOAK_VERSION: 26.7.4
            KEYCLOAK_CLIENT_VERSION: 26.0.13
          - KEYCLOAK_VERSION: 26.8.3
            CHECK_FAILSAFE: true
            KEYCLOAK_CLIENT_VERSION: 26.0.13
    steps:
      - run: ./mvnw verify
"""
LOG = f"""2026-12-31T18:29:14.1Z secret-from-the-log
2026-12-31T18:29:14.2Z 26.8.3 pass {SUITE}ImportRolesIT$Nested#shouldCreate
2026-12-31T18:29:14.2Z 26.8.3 pass {SUITE}ImportRolesIT#shouldUpdate(String)[1]
2026-12-31T18:29:14.2Z 26.8.3 expected-skip {SUITE}ImportClientsIT#shouldSkip FGAP v2 | needs 26.2
2026-12-31T18:29:14.2Z 26.8.3 failure {SUITE}ImportUsersIT#shouldFail
2026-12-31T18:29:14.3Z 26.8.3 expected-skip=1 failure=1 pass=2
"""


def run(**changes):
    return {"id": 5, "conclusion": "failure", "event": "push", "head_branch": "main", "path": ".github/workflows/ci.yaml",
            "head_repository": {"full_name": "adorsys/keycloak-config-cli"}, "head_sha": SHA,
            "updated_at": "2026-12-31T18:32:21Z", **changes}


def github(runs, log=LOG):
    def fetch(path, raw=False):
        if path.startswith("actions/workflows/"):
            return json.dumps({"workflow_runs": runs}).encode()
        if path.startswith("actions/runs/5/jobs"):
            return json.dumps({"jobs": [
                {"id": 1, "name": "build (25.0.1, true, 25.0.1, true)", "conclusion": "cancelled"},
                {"id": 2, "name": "build (26.1.0, 26.0.4)", "conclusion": "success"},
                {"id": 4, "name": "build (26.8.3, true, 26.0.13, true)", "conclusion": "failure"}]}).encode()
        if path.startswith("contents/pom.xml"):
            return b"<version>4.2.0</version><artifactId>keycloak-config-cli</artifactId><version>6.6.1-SNAPSHOT</version>"
        if path.startswith("contents/"):
            return WORKFLOW.encode()
        if path == "actions/jobs/4/logs":
            return log.encode()
        raise OSError(path)
    return fetch


class CiEvidenceTest(unittest.TestCase):
    def test_reads_the_matrix(self):
        self.assertEqual(["25.0.1", "26.1.0", "26.7.4", "26.8.3"], [row["keycloak"] for row in matrix(WORKFLOW)])
        with self.assertRaises(EvidenceError):
            matrix("matrix:\n  steps:")

    def test_keeps_every_state_apart(self):
        evidence = collect(github([run()]))
        self.assertEqual(["cancelled", "passed", "missing", "failed"], [row["build"] for row in evidence["versions"]])
        checks = evidence["versions"][3]["checks"]
        self.assertEqual({"ImportRolesIT": 2}, checks["passed"])
        self.assertEqual(["expected skip", "failed"], [item["result"] for item in checks["others"]])

        page = render(evidence, NOW)
        self.assertIn("| 25.0.1 | 25.0.1 | cancelled | not recorded |", page)
        # a green build does not say which tests ran
        self.assertIn("| 26.1.0 | 26.0.4 | passed | not recorded |", page)
        self.assertIn("| 26.7.4 | 26.0.13 | missing | not recorded |", page)
        self.assertIn("| 26.8.3 | 26.0.13 | failed | 2 passed, 1 expected skip, 1 failed |", page)
        self.assertNotIn("These results are old", page)

    def test_only_uses_completed_builds_of_main(self):
        others = [run(id=6, conclusion="cancelled"), run(id=7, event="pull_request"), run(id=8, head_branch="other"),
                  run(id=9, head_repository={"full_name": "someone/keycloak-config-cli"}), run(id=10, path="other.yaml")]
        self.assertEqual(5, collect(github([*others, run()]))["run"])
        with self.assertRaises(EvidenceError):
            collect(github(others))

    def test_does_not_show_incomplete_checks(self):
        self.assertIsNone(parse_checks("", "26.8.3"))
        self.assertIsNone(parse_checks(LOG.replace("pass=2", "pass=3"), "26.8.3"))
        self.assertIsNone(parse_checks(LOG.rpartition("2026")[0], "26.8.3"))

    def test_does_not_copy_the_log_and_escapes_values(self):
        evidence = collect(github([run()], LOG.replace("needs 26.2", "<script>alert(1)</script> [x](http://x)")))
        self.assertNotIn("secret-from-the-log", json.dumps(evidence))
        page = render(evidence, NOW)
        self.assertNotIn("<script>", page)
        self.assertNotIn("[x](", page)
        self.assertIn("FGAP v2 &#124; ", page)

    def test_warns_about_old_results(self):
        self.assertIn("These results are old", render(collect(github([run()])), datetime(2027, 3, 1, tzinfo=timezone.utc)))

    def test_keeps_the_last_results_when_the_refresh_fails(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory, "evidence.json")
            refresh(path, github([run()]))
            before = path.read_text()
            for fetch in (github([]), github([run(head_sha="x")]), github([run(id=6)])):
                with self.subTest(), self.assertRaises((EvidenceError, OSError)):
                    refresh(path, fetch)
                self.assertEqual(before, path.read_text())


if __name__ == "__main__":
    unittest.main()
