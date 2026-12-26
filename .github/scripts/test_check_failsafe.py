import contextlib
import io
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from check_failsafe import CURRENT, LEGACY, check, policy


# Keep reports synthetic. Real Failsafe XML includes properties, logs and credentials.
SAMPLE = """<testsuite name="ExampleIT" tests="2" skipped="1">
  <testcase classname="ExampleIT" name="create"/>
  <testcase classname="ExampleIT" name="legacy"><skipped/></testcase>
</testsuite>"""
CREATE = "ExampleIT#create"
LEGACY_CASE = "ExampleIT#legacy"


class FailsafeTest(unittest.TestCase):
    def run_check(self, xml, *expected, failed=True):
        with TemporaryDirectory() as root, contextlib.redirect_stdout(io.StringIO()) as output:
            if xml is not None:
                Path(root, "TEST-ExampleIT.xml").write_text(xml)
            result = check(Path(root), CURRENT, {CREATE}, {LEGACY_CASE: "legacy only"}, {"OldIT#old": "excluded"})
        self.assertEqual(failed, result, output.getvalue())
        for text in expected:
            self.assertIn(text, output.getvalue())

    def test_reports_names_and_reasons(self):
        self.run_check(SAMPLE, f"{CURRENT} pass {CREATE}", f"expected-skip {LEGACY_CASE} legacy only",
                       "not-applicable OldIT#old excluded", failed=False)

    def test_same_skip_count_different_method(self):
        xml = SAMPLE.replace('"create"', '"swap"').replace('"legacy"', '"create"').replace('"swap"', '"legacy"')
        self.run_check(xml, f"unexpected-skip {CREATE}", f"stale-exception {LEGACY_CASE}")

    def test_missing_required_scenario(self):
        self.run_check(SAMPLE.replace('name="create"', 'name="other"'), f"missing {CREATE}")

    def test_stale_rules(self):
        self.run_check(SAMPLE.replace('<skipped/>', '').replace('skipped="1"', 'skipped="0"'), f"stale-exception {LEGACY_CASE}")
        self.run_check(SAMPLE.replace('"legacy"', '"other"'), f"stale-exception {LEGACY_CASE}")
        self.run_check(SAMPLE.replace('ExampleIT" name="create"', 'OldIT" name="old"'), "stale-exception OldIT#old")

    def test_failures_and_retries(self):
        for tag in ("failure", "error"):
            with self.subTest(tag=tag):
                xml = SAMPLE.replace('name="create"/>', f'name="create"><{tag}/><rerun{tag.title()}/></testcase>')
                self.run_check(xml, f"{tag} {CREATE}", f"retries {CREATE} 1")

    def test_flaky_pass_keeps_retry_count(self):
        xml = SAMPLE.replace('name="create"/>', 'name="create"><flakyFailure/><flakyError/></testcase>')
        self.run_check(xml, f"pass {CREATE}", f"retries {CREATE} 2", failed=False)

    def test_missing_empty_and_invalid_reports(self):
        for xml in (None, "", "<testsuite>", '<testsuite tests="0"/>', '<testsuite tests="1"><testcase/></testsuite>',
                    SAMPLE.replace('tests="2"', 'tests="3"'), SAMPLE.replace('<skipped/>', '<skipped/><error/>'),
                    SAMPLE.replace('<skipped/>', ''), SAMPLE.replace('name="create"/>', 'name="create"><rerunError/></testcase>')):
            with self.subTest(xml=xml):
                self.run_check(xml, "invalid-report")

    def test_compile_time_exclusion_is_version_specific(self):
        current, _, _ = policy(CURRENT)
        legacy, _, excluded = policy(LEGACY)
        self.assertTrue(excluded)
        self.assertTrue(excluded.keys() <= current)
        self.assertTrue(legacy.isdisjoint(excluded))
        with self.assertRaises(ValueError):
            policy("unreviewed")


if __name__ == "__main__":
    unittest.main()
