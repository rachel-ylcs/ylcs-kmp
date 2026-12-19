"""Regression coverage for matching Gradle timings to benchmark targets."""

import importlib.util
import json
from pathlib import Path
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "benchmark_report.py"
SPEC = importlib.util.spec_from_file_location("benchmark_report", SCRIPT)
report = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(report)


class BenchmarkReportTest(unittest.TestCase):
    def test_summary_matches_target_names_and_sums_timings(self):
        timings = {"desktop": 60, "js": 10, "wasmJs": 20, "mingwX64": 90, "linuxX64": 30}
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for target, seconds in (timings | {"macos": 71, "windows": 91}).items():
                path = root / f"{target}.timing.json"
                path.write_text(json.dumps({"target": target, "seconds": seconds}), encoding="utf-8")
            loaded = report.load_timing(root)

        self.assertEqual(loaded, timings | {"macosArm64": 71})
        sample = {("example.ComposeBenchmark.run", ()): (1.0, None, "ns/op")}
        results = {target: sample for target in loaded if target != "linuxX64"}
        summary = report.render(results, loaded)
        self.assertIn("| desktop | 1 | 1m 00s |", summary)
        self.assertIn("| mingwX64 | 1 | 1m 30s |", summary)
        self.assertIn("| macosArm64 | 1 | 1m 11s |", summary)
        self.assertIn("| linuxX64 | 0 | 30s |", summary)
        self.assertIn("| **累计** | 5 | 4m 41s |", summary)
