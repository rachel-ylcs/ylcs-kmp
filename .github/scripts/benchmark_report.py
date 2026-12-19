"""Merge kotlinx-benchmark JSON reports into per-class cross-platform tables and summary.

The raw files are `<run>/<target>.json` produced by every matrix job, so the same
target can appear multiple times. Each matrix job also drops a `<target>.timing.json`
recording its wall-clock seconds. Standard library only.
"""

import argparse
import json
import os
from pathlib import Path
import sys

TARGET_ORDER = ["desktop", "js", "wasmJs", "mingwX64", "linuxX64", "macosArm64"]
LEGACY_TIMING_TARGETS = {
    "jvm": "desktop",
    "web-js": "js",
    "web-wasm": "wasmJs",
    "windows": "mingwX64",
    "linux": "linuxX64",
    "macos": "macosArm64",
}
OUTPUT_DIR = Path("build/benchmark-report")
SUMMARY_LIMIT = 900_000  # GitHub accepts at most 1 MiB per step summary.


def target_order(target: str) -> tuple:
    return (TARGET_ORDER.index(target), "") if target in TARGET_ORDER else (len(TARGET_ORDER), target)


def is_benchmark_report(entries) -> bool:
    return (
        isinstance(entries, list)
        and bool(entries)
        and all(isinstance(entry, dict) and "benchmark" in entry and "primaryMetric" in entry for entry in entries)
    )


def load_results(root: Path) -> dict:
    """Return {target: {(benchmark, params): metric}}."""
    results = {}
    for path in sorted(root.rglob("*.json")):
        try:
            entries = json.loads(path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError):
            continue
        if not is_benchmark_report(entries):
            continue
        bucket = results.setdefault(path.stem, {})
        for entry in entries:
            params = entry.get("params") or {}
            key = (entry["benchmark"], tuple(sorted(params.items())))
            metric = entry["primaryMetric"]
            bucket[key] = (metric.get("score"), metric.get("scoreError"), metric.get("scoreUnit", ""))
    return results


def load_timing(root: Path) -> dict:
    """Return {target: wall-clock seconds} from the per-job `<target>.timing.json` files."""
    timing = {}
    for path in sorted(root.rglob("*.timing.json")):
        try:
            payload = json.loads(path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError):
            continue
        if not isinstance(payload, dict):
            continue
        target = payload.get("target")
        seconds = payload.get("seconds")
        if isinstance(target, str) and isinstance(seconds, int) and seconds >= 0:
            canonical = LEGACY_TIMING_TARGETS.get(target)
            if canonical is None:
                timing[target] = seconds
            else:
                timing.setdefault(canonical, seconds)
    return timing


def duration(seconds: int) -> str:
    if seconds < 60:
        return f"{seconds}s"
    minutes, rest = divmod(seconds, 60)
    return f"{minutes}m {rest:02d}s"


def cell(metric) -> str:
    if metric is None:
        return "—"
    score, error, unit = metric
    if score is None:
        return "—"
    suffix = f" {unit}" if unit else ""
    if error is None or error != error:
        return f"{score:.3f}{suffix}"
    return f"{score:.3f} ±{error:.3f}{suffix}"


def param_order(key) -> tuple:
    return tuple(int(value) if str(value).isdigit() else str(value) for _, value in key[1])


def render_timing(targets: list, results: dict, timing: dict) -> list:
    lines = [
        "**各平台 Gradle 任务耗时**",
        "",
        "| 平台 | 用例数 | 耗时 |",
        "| --- | --- | --- |",
    ]
    total_cases = 0
    total_seconds = 0
    for target in targets:
        cases = len(results.get(target, {}))
        total_cases += cases
        seconds = timing.get(target)
        if seconds is None:
            lines.append(f"| {target} | {cases} | — |")
        else:
            total_seconds += seconds
            lines.append(f"| {target} | {cases} | {duration(seconds)} |")
    if any(target in timing for target in targets):
        lines.append(f"| **累计** | {total_cases} | {duration(total_seconds)} |")
    return lines


def render_class(class_name: str, keys: dict, targets: list) -> list:
    has_params = any(any(key[1]) for key in keys)
    header = ["用例", "参数", *targets] if has_params else ["用例", *targets]
    lines = [f"#### {class_name}", "", "| " + " | ".join(header) + " |", "| " + " | ".join("---" for _ in header) + " |"]
    for key in sorted(keys, key=lambda item: (item[0].rsplit(".", 1)[-1], param_order(item))):
        name = key[0].split(".")[-1]
        rendered = " ".join(f"{k}={v}" for k, v in key[1])
        values = [cell(keys[key].get(target)) for target in targets]
        row = [name, rendered, *values] if has_params else [name, *values]
        lines.append("| " + " | ".join(row) + " |")
    return lines


def render(results: dict, timing: dict) -> str:
    targets = sorted(results, key=target_order)

    grouped = {}
    for target in targets:
        for key, metric in results[target].items():
            grouped.setdefault(key[0].rsplit(".", 1)[0], {}).setdefault(key, {})[target] = metric

    lines = render_timing(sorted(results.keys() | timing.keys(), key=target_order), results, timing)
    for class_name in grouped:
        lines.append("")
        lines.extend(render_class(class_name.rsplit(".", 1)[-1], grouped[class_name], targets))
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

    root = Path(args.input)
    results = load_results(root)
    if not results:
        emit("### Benchmark 结果\n\n未找到任何基准报告，请检查对应矩阵作业是否失败。")
        return 1

    timing = load_timing(root)
    report = render(results, timing)
    emit("### Benchmark 结果\n\n" + report)

    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    combined = {
        target: [{"benchmark": key[0], "params": dict(key[1]), "score": value[0], "scoreError": value[1], "unit": value[2]}
                 for key, value in sorted(results[target].items())]
        for target in sorted(results, key=target_order)
    }
    (OUTPUT_DIR / "benchmarks.json").write_text(json.dumps(combined, ensure_ascii=False, indent=2), encoding="utf-8")
    (OUTPUT_DIR / "timing.json").write_text(json.dumps(timing, ensure_ascii=False, indent=2), encoding="utf-8")
    (OUTPUT_DIR / "summary.md").write_text(report + "\n", encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
