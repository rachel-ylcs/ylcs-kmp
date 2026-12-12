"""Merge kotlinx-benchmark JSON reports into one cross-platform table and summary.

The raw files are `<run>/<target>.json` produced by every matrix job, so the same
target can appear multiple times; use only Python's standard library.
"""

import argparse
import json
import os
from pathlib import Path
import sys

TARGET_ORDER = ["jvm", "js", "wasmJs", "mingwX64", "linuxX64", "macosArm64"]
OUTPUT_DIR = Path("build/benchmark-report")
SUMMARY_LIMIT = 900_000  # GitHub accepts at most 1 MiB per step summary.


def target_order(target: str) -> tuple:
    return (TARGET_ORDER.index(target), "") if target in TARGET_ORDER else (len(TARGET_ORDER), target)


def load_results(root: Path) -> tuple:
    """Return {target: {(benchmark, params): metric}} and the set of run directories."""
    results = {}
    runs = set()
    for path in sorted(root.rglob("*.json")):
        try:
            entries = json.loads(path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError):
            continue
        if not isinstance(entries, list) or not entries:
            continue
        if not all(isinstance(entry, dict) and "benchmark" in entry and "primaryMetric" in entry for entry in entries):
            continue
        target = path.stem
        runs.add(path.parent.name)
        bucket = results.setdefault(target, {})
        for entry in entries:
            params = entry.get("params") or {}
            key = (entry["benchmark"], tuple(sorted(params.items())))
            metric = entry["primaryMetric"]
            bucket[key] = (metric.get("score"), metric.get("scoreError"), metric.get("scoreUnit", ""))
    return results, runs


def cell(metric) -> str:
    if metric is None:
        return "—"
    score, error, _ = metric
    if score is None:
        return "—"
    if error is None or error != error:
        return f"{score:.3f}"
    return f"{score:.3f} ±{error:.3f}"


def param_order(key) -> tuple:
    return tuple(int(value) if str(value).isdigit() else str(value) for _, value in key[1])


def render(results: dict) -> str:
    targets = sorted(results, key=target_order)
    keys = {}
    for target in targets:
        for key, metric in results[target].items():
            keys.setdefault(key, {})[target] = metric
    ordered = sorted(keys, key=lambda key: (key[0], param_order(key)))

    lines = ["| 用例 | 参数 | " + " | ".join(targets) + " |", "| --- | --- | " + " | ".join("---" for _ in targets) + " |"]
    for key in ordered:
        benchmark, params = key
        name = benchmark.split(".")[-1]
        rendered = " ".join(f"{k}={v}" for k, v in params)
        lines.append(f"| {name} | {rendered} | " + " | ".join(cell(keys[key].get(target)) for target in targets) + " |")

    units = {metric[2] for target in targets for metric in results[target].values() if metric and metric[2]}
    if units:
        lines.append("")
        lines.append("单位：" + "、".join(sorted(units)))
    return "\n".join(lines)


def emit(text: str) -> None:
    print(text)
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary and len(text) < SUMMARY_LIMIT:
        with Path(summary).open("a", encoding="utf-8") as stream:
            stream.write(text + "\n")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", default="build/benchmark-input", help="directory with downloaded artifacts")
    args = parser.parse_args()

    results, runs = load_results(Path(args.input))
    if not results:
        emit("### Benchmark 结果\n\n未找到任何基准报告，请检查对应矩阵作业是否失败。")
        return 1

    report = render(results)
    emit("### Benchmark 结果\n\n" + report)
    emit(f"\n运行目录：{', '.join(sorted(runs))}")

    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    combined = {
        target: [{"benchmark": key[0], "params": dict(key[1]), "score": value[0], "scoreError": value[1], "unit": value[2]}
                 for key, value in sorted(results[target].items())]
        for target in sorted(results, key=target_order)
    }
    (OUTPUT_DIR / "benchmarks.json").write_text(json.dumps(combined, ensure_ascii=False, indent=2), encoding="utf-8")
    (OUTPUT_DIR / "summary.md").write_text(report + "\n", encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
