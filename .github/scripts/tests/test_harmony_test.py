"""Regression tests for OHOS native TeamCity-to-JUnit conversion."""
import importlib.util
from pathlib import Path
import unittest

SPEC = importlib.util.spec_from_file_location("harmony_test", Path(__file__).resolve().parents[1] / "harmony_test.py")
harmony = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(harmony)


class HarmonyReportTest(unittest.TestCase):
    def test_pass_fail_and_skip(self):
        suite = harmony.parse_events("""
##teamcity[testSuiteStarted name='demo.CoreTest']
##teamcity[testStarted name='pass']
##teamcity[testFinished name='pass' duration='25']
##teamcity[testStarted name='fail']
##teamcity[testFailed name='fail' message='expected |'x|' |[actual|]' details='line 1|nline 2']
##teamcity[testFinished name='fail' duration='8']
##teamcity[testIgnored name='skip' message='not available']
##teamcity[testSuiteFinished name='demo.CoreTest']
""")
        self.assertEqual(suite.get("tests"), "3")
        self.assertEqual(suite.get("failures"), "1")
        self.assertEqual(suite[0].get("time"), "0.025")
        self.assertEqual(suite[1].find("failure").get("message"), "expected 'x' [actual]")
        self.assertEqual(suite[1].find("failure").text, "line 1\nline 2")
        self.assertIsNotNone(suite[2].find("skipped"))

    def test_reject_missing_or_incomplete_events(self):
        for output in ("", "##teamcity[testStarted name='crash']", "##teamcity[testFinished name='unknown']"):
            with self.subTest(output=output), self.assertRaises(ValueError):
                harmony.parse_events(output)


if __name__ == "__main__":
    unittest.main()
