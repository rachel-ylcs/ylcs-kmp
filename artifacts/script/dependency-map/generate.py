#!/usr/bin/env python3
"""ylcs-kmp 依赖图谱生成器。

流程：
  1. 用 Gradle 离线/在线解析根工程与 Harmony 独立工作区的编译依赖（调用同目录 dump.init.gradle）
  2. 解析所有 libs.versions.toml 与 build.gradle.kts 声明
  3. 汇总为 data.json（逻辑库折叠、显隐式区分、移除影响模拟）
  4. 生成自包含网页 index.html（写入本目录）

中间产物统一放在 <repo>/outputs/dependency-map-cache（已被 .gitignore 忽略），
本脚本目录只保留脚本、模板与生成的 index.html。
"""
import argparse, json, os, shutil, subprocess, sys, time
from pathlib import Path

TOOL_DIR = Path(__file__).resolve().parent


def find_root() -> Path:
    env = os.environ.get("DEPMAP_ROOT")
    if env:
        return Path(env).resolve()
    p = TOOL_DIR
    while p != p.parent:
        if (p / "settings.gradle.kts").is_file():
            return p
        p = p.parent
    raise RuntimeError("找不到仓库根目录（settings.gradle.kts）")


def build_wrapper_cmd(root: Path, script: Path, gradle_args: list[str]):
    if os.name == "nt":
        wrapper = root / "gradlew.bat"
        return ["cmd", "/c", str(wrapper)] + gradle_args
    wrapper = root / "gradlew"
    if not os.access(wrapper, os.X_OK):
        os.chmod(wrapper, 0o755)
    return [str(wrapper)] + gradle_args


def run_step(label: str, cmd: list[str], env=None, cwd=None, log_path: Path | None = None, verbose=False):
    print(f"==> {label}")
    start = time.time()
    if log_path is not None:
        log_path.parent.mkdir(parents=True, exist_ok=True)
        with open(log_path, "w", encoding="utf-8", errors="replace") as logf:
            proc = subprocess.run(cmd, cwd=cwd, env=env, stdout=logf, stderr=subprocess.STDOUT)
        if proc.returncode != 0:
            print(f"命令失败（退出码 {proc.returncode}），日志尾部：")
            tail = log_path.read_text(encoding="utf-8", errors="replace").splitlines()[-30:]
            print("\n".join(tail))
            raise SystemExit(proc.returncode)
        if verbose:
            print(f"   日志：{log_path}")
    else:
        proc = subprocess.run(cmd, cwd=cwd, env=env, capture_output=True, text=True, encoding="utf-8", errors="replace")
        if proc.returncode != 0:
            if proc.stdout: print(proc.stdout[-4000:])
            if proc.stderr: print(proc.stderr[-2000:])
            raise SystemExit(proc.returncode)
        if verbose and proc.stdout:
            print(proc.stdout.strip())
    print(f"   完成，用时 {time.time() - start:.1f}s")


def main():
    parser = argparse.ArgumentParser(description="生成 ylcs-kmp 依赖图谱网页")
    parser.add_argument("--offline", action="store_true", help="Gradle 使用 --offline（依赖已在本地缓存时更快）")
    parser.add_argument("--skip-gradle", action="store_true", help="跳过 Gradle 解析，复用 cache 中的 raw 数据，仅重新解析声明并生成网页")
    parser.add_argument("--verbose", action="store_true", help="输出 Gradle 日志位置与子步骤输出")
    parser.add_argument("--root", help="仓库根目录（默认自动向上查找 settings.gradle.kts）")
    parser.add_argument("--cache", help="中间产物缓存目录（默认 <repo>/outputs/dependency-map-cache）")
    args = parser.parse_args()

    root = Path(args.root).resolve() if args.root else find_root()
    cache = Path(args.cache).resolve() if args.cache else (root / "outputs" / "dependency-map-cache")

    dump_script = TOOL_DIR / "dump.init.gradle"
    env = os.environ.copy()
    env["DEPMAP_ROOT"] = str(root)
    env["DEPMAP_CACHE"] = str(cache)
    env["DEPMAP_HTML_DIR"] = str(TOOL_DIR)
    env["DEPMAP_DATA"] = str(cache / "data.json")
    if args.verbose:
        env["PYTHONIOENCODING"] = "utf-8"

    cache.mkdir(parents=True, exist_ok=True)
    print(f"仓库根目录：{root}")
    print(f"临时缓存：  {cache}")
    print(f"网页输出：  {TOOL_DIR / 'index.html'}")

    gradle_flags = ["--offline"] if args.offline else []

    if args.skip_gradle:
        print("==> 跳过 Gradle 解析（--skip-gradle）")
        if not (cache / "raw").is_dir() or not (cache / "raw_harmony").is_dir():
            raise SystemExit("cache 中缺少 raw / raw_harmony，请先完整运行一次（去掉 --skip-gradle）")
    else:
        for d in ("raw", "raw_harmony"):
            target = cache / d
            if target.exists():
                shutil.rmtree(target)
            target.mkdir(parents=True, exist_ok=True)

        run_step("解析根工程依赖（Android / Desktop JVM / Web JS / Wasm / Native Compose Win·Linux·macOS / iOS）",
                 build_wrapper_cmd(root, dump_script, gradle_flags + [
                     "-I", str(dump_script),
                     "dumpDependencyGraph",
                     f"-Ddump.dir={cache / 'raw'}",
                 ]), cwd=root, log_path=cache / "gradle-root.log", verbose=args.verbose)

        run_step("解析 Harmony 独立工作区依赖（ohosArm64）",
                 build_wrapper_cmd(root, dump_script, gradle_flags + [
                     "-p", "gradle/harmony",
                     "-I", str(dump_script),
                     "dumpDependencyGraph",
                     f"-Ddump.dir={cache / 'raw_harmony'}",
                 ]), cwd=root, log_path=cache / "gradle-harmony.log", verbose=args.verbose)

    run_step("解析版本目录与 build.gradle.kts 声明", [sys.executable, str(TOOL_DIR / "parse_declared.py")], env=env, cwd=root)
    run_step("聚合依赖图与移除影响模拟", [sys.executable, str(TOOL_DIR / "build_data.py")], env=env, cwd=root)
    run_step("生成单文件网页 index.html", [sys.executable, str(TOOL_DIR / "build_html.py")], env=env, cwd=root)

    data_file = cache / "data.json"
    if data_file.is_file():
        try:
            d = json.load(open(data_file, encoding="utf-8"))
            print(f"摘要：{len(d.get('modules', {}))} 个模块 · {len(d.get('libs', {}))} 个逻辑库 · {len(d.get('meta', {}).get('platforms', []))} 个平台")
        except Exception:
            pass
    print(f"完成：{TOOL_DIR / 'index.html'}")


if __name__ == "__main__":
    main()
