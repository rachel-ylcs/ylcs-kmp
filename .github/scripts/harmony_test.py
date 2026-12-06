"""Execute staged Kotlin/Native OHOS test binaries and convert TeamCity events to JUnit."""
import argparse
import os
from pathlib import Path
import re
import subprocess
import uuid
import xml.etree.ElementTree as ET


EVENT = re.compile(r"##teamcity\[(\w+)\s+((?:[^\]|]|\|.)*)\]")
ATTRIBUTE = re.compile(r"(\w+)='((?:[^'|]|\|.)*)'")
ESCAPES = {"n": "\n", "r": "\r", "'": "'", "[": "[", "]": "]", "|": "|"}


def unescape(value):
    return re.sub(r"\|(.)", lambda m: ESCAPES.get(m[1], m[1]), value)


def parse_events(output):
    suite = ET.Element("testsuite", name="HarmonyOS")
    suites, active = [], {}
    for event in EVENT.finditer(output):
        kind, data = event.groups()
        attrs = {k: unescape(v) for k, v in ATTRIBUTE.findall(data)}
        name = attrs.get("name", "")
        if kind == "testSuiteStarted":
            suites.append(name)
        elif kind == "testSuiteFinished":
            if not suites or suites.pop() != name:
                raise ValueError("Unbalanced test suite")
        elif kind in {"testStarted", "testIgnored"}:
            if name in active:
                case = active[name]
            else:
                case = ET.SubElement(suite, "testcase", name=name, classname=".".join(suites))
                if kind == "testStarted":
                    active[name] = case
            if kind == "testIgnored":
                ET.SubElement(case, "skipped", message=attrs.get("message", ""))
        elif kind == "testFailed":
            if name not in active:
                raise ValueError("Failure without testStarted: " + name)
            ET.SubElement(active[name], "failure", message=attrs.get("message", "")).text = attrs.get("details", "")
        elif kind == "testFinished":
            if name not in active:
                raise ValueError("Finish without testStarted: " + name)
            active.pop(name).set("time", str(int(attrs.get("duration", "0")) / 1000))
    if active or suites or not len(suite):
        raise ValueError("Incomplete or empty Kotlin/Native test report")
    suite.set("tests", str(len(suite)))
    suite.set("failures", str(len(suite.findall("testcase/failure"))))
    return suite


def run(args):
    root = Path(args.root).resolve()
    binaries = Path(args.binaries).resolve()
    files = sorted(binaries.glob("ylcs-module/**/*.kexe"))
    if not files:
        raise RuntimeError("No staged OHOS test binaries")
    if not args.target:
        raise RuntimeError("Specify an HDC device using --target")
    for old in (root / "ylcs-module").glob("**/build/test-results/harmonyTest/TEST-*.xml"):
        old.unlink()
    hdc = [args.hdc, "-t", args.target]

    def call(*cmd, check=True):
        result = subprocess.run(hdc + list(cmd), text=True, stdout=subprocess.PIPE,
                                stderr=subprocess.STDOUT, check=False, timeout=300)
        if check and result.returncode:
            raise RuntimeError(result.stdout)
        return result

    if call("shell", "uname -m").stdout.strip() not in {"aarch64", "arm64"}:
        raise RuntimeError("An ARM64 OHOS test device is required")
    failed = False
    for binary in files:
        module = binary.parent.relative_to(binaries)
        remote = "/data/local/tmp/ylcs-test-" + uuid.uuid4().hex
        try:
            call("file", "send", str(binary), remote)
            call("shell", "chmod 700 " + remote)
            result = call("shell", remote + " --ktest_logger=TEAMCITY; code=$?; echo __YLCS_EXIT__=$code", check=False)
            print(result.stdout, flush=True)
            exits = re.findall(r"(?m)^__YLCS_EXIT__=(\d+)\s*$", result.stdout)
            suite = parse_events(result.stdout)
            report = root / module / "build/test-results/harmonyTest/TEST-harmony.xml"
            report.parent.mkdir(parents=True, exist_ok=True)
            ET.ElementTree(suite).write(report, encoding="utf-8", xml_declaration=True)
            failed |= result.returncode != 0 or exits != ["0"] or suite.get("failures") != "0"
        finally:
            call("shell", "rm -f " + remote, check=False)
    return int(failed)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--binaries", required=True)
    parser.add_argument("--root", default=".")
    parser.add_argument("--hdc", default=os.environ.get("HDC", "hdc"))
    parser.add_argument("--target", required=True)
    raise SystemExit(run(parser.parse_args()))
