"""Build Skiko and its selected Skia revision using the public OpenHarmony SDK."""

import argparse
from concurrent.futures import ThreadPoolExecutor
from importlib.machinery import SourceFileLoader
from importlib.util import module_from_spec, spec_from_loader
import os
from pathlib import Path
import re
import subprocess
import sys


def run(command, cwd=None, env=None, **kwargs):
    return subprocess.run(command, cwd=cwd, env=env, check=True, text=True, **kwargs)


def prepare_skia(skiko, cache, offline, output):
    properties = (skiko / "gradle.properties").read_text(encoding="utf-8")
    match = re.search(r"^dependencies\.skia=(m[0-9]+-([0-9a-f]+))[ \t]*$", properties, re.M)
    if not match:
        raise RuntimeError("Skiko does not declare a valid Skia release")
    tag, short_commit = match.groups()
    skia = cache / "source"
    origin = "https://github.com/JetBrains/skia.git"
    if not (skia / ".git").is_dir():
        if offline:
            raise RuntimeError(f"Offline Skia checkout is missing: {tag}")
        cache.mkdir(parents=True, exist_ok=True)
        run(["git", "clone", "--depth", "1", "--branch", tag, origin, skia])

    def git(*args):
        return run(["git", *args], skia, capture_output=True).stdout.strip()

    if git("remote", "get-url", "origin") != origin or git("status", "--porcelain", "--untracked-files=no"):
        raise RuntimeError(f"Expected a clean Skia checkout: {skia}")
    if git("tag", "--list", tag) != tag:
        if offline:
            raise RuntimeError(f"Offline Skia tag is missing: {tag}")
        ref = f"refs/tags/{tag}"
        git("fetch", "--depth", "1", "origin", f"{ref}:{ref}")
    commit = git("rev-parse", f"refs/tags/{tag}^{{commit}}")
    if not commit.startswith(short_commit):
        raise RuntimeError(f"Skia tag {tag} points to {commit}")
    if git("rev-parse", "HEAD") != commit:
        git("checkout", "--detach", commit)

    loader = SourceFileLoader("git_sync_deps", str(skia / "tools/git-sync-deps"))
    deps = module_from_spec(spec_from_loader(loader.name, loader))
    loader.exec_module(deps)
    pins = deps.parse_file_to_dict(skia / "DEPS")["deps"]
    for name in ("expat", "freetype", "harfbuzz", "icu", "libjpeg-turbo", "libpng", "libwebp", "wuffs",
                 "vulkanmemoryallocator"):
        path = f"third_party/externals/{name}"
        repo, revision = pins[path].rsplit("@", 1)
        checkout = skia / path
        installed = run(["git", "-C", checkout, "rev-parse", "HEAD"], capture_output=True).stdout.strip() if (checkout / ".git").exists() else ""
        if installed == revision:
            continue
        if offline:
            raise RuntimeError(f"Offline Skia dependency is missing: {name}@{revision}")
        deps.git_checkout_to_directory(deps.git_executable(), repo, revision, str(checkout), True, True)

    gn_fetch = skia / "bin/fetch-gn"
    gn_pin = re.search(r"(?m)^\s*rev\s*=\s*['\"]([0-9a-f]{40})['\"]", gn_fetch.read_text(encoding="utf-8"))
    if not gn_pin:
        raise RuntimeError("Skia does not declare a GN revision")
    gn = skia / "bin" / ("gn.exe" if os.name == "nt" else "gn")

    def has_pinned_gn():
        return gn.is_file() and gn_pin[1][:12] in run([gn, "--version"], capture_output=True).stdout

    if not has_pinned_gn():
        if offline:
            raise RuntimeError(f"Offline Skia GN revision {gn_pin[1]} is missing: {gn}")
        scratch = output / "download"
        scratch.mkdir(exist_ok=True)
        run([sys.executable, gn_fetch], env={**os.environ, "TMP": str(scratch), "TEMP": str(scratch), "TMPDIR": str(scratch)})
        if not has_pinned_gn():
            raise RuntimeError(f"Unexpected Skia GN revision: {gn}")
    return skia, gn


def skia_archives(skia, gn, sdk, output, workers):
    suffix = ".exe" if os.name == "nt" else ""
    target = "aarch64-linux-ohos"
    sysroot = (sdk / "sysroot").as_posix()
    args = f"""target_os = "linux"
target_cpu = "arm64"
cc = "clang{suffix}"
cxx = "clang++{suffix}"
ar = "llvm-ar{suffix}"
target_cc = "clang{suffix} --target={target}"
target_cxx = "clang++{suffix} --target={target}"
extra_cflags = [ "--sysroot={sysroot}", "-fPIC", "-fvisibility=hidden", "-mno-outline-atomics", "-D_LIBCPP_ENABLE_EXPERIMENTAL" ]
extra_asmflags = [ "--sysroot={sysroot}", "-fPIC" ]
is_official_build = true
skia_enable_tools = false
skia_enable_graphite = false
skia_enable_pdf = false
skia_use_system_expat = false
skia_use_system_freetype2 = false
skia_use_system_harfbuzz = false
skia_use_system_icu = false
skia_use_system_libjpeg_turbo = false
skia_use_system_libpng = false
skia_use_system_libwebp = false
skia_use_system_zlib = true
skia_use_partition_alloc = false
skia_use_piex = false
skia_use_dng_sdk = false
skia_use_fontconfig = false
skia_use_x11 = false
skia_use_egl = true
skia_use_vulkan = true
skia_gl_standard = "gles"
"""
    (output / "args.gn").write_text(args, encoding="utf-8")
    if os.name == "nt":
        # Skia's GN toolchain invokes python3 for archive creation.
        (output / "python3.cmd").write_text(f'@"{sys.executable}" %*\n', encoding="utf-8")
    env = {**os.environ, "PATH": os.pathsep.join([str(output), str(sdk / "llvm/bin"), os.environ["PATH"]])}
    run([gn, f"--script-executable={sys.executable}", "gen", output, "--fail-on-unused-args"], skia, env)
    ninja = sdk / f"build-tools/cmake/bin/ninja{suffix}"
    targets = ["skia", "skparagraph", "skshaper", "svg"]
    run([ninja, "-j", str(workers), *targets, "skottie"], output, env)

    def archives_for(selected):
        graph = run([ninja, "-t", "graph", *selected], output, env, capture_output=True).stdout
        return set(re.findall(r'label="([^"]+\.a)"', graph))

    archives = archives_for(targets)
    skottie = archives_for(["skottie"]) - archives
    if not {"libskia.a", "libskparagraph.a", "libsvg.a"}.issubset(archives):
        raise RuntimeError(f"Missing Skia libraries in Ninja graph: {archives}")
    if not {"libskottie.a", "libsksg.a"}.issubset(skottie):
        raise RuntimeError(f"Missing Skottie libraries in Ninja graph: {skottie}")
    return sorted(archives), sorted(skottie)


def skiko_objects(skia, skiko, adaptation, sdk, output, vulkan_window_source, workers):
    src = skiko / "src"
    common = src / "commonMain/cpp/common"
    native = src / "nativeJsMain/cpp"
    ganesh = skiko / "skiko-ganesh/src"
    ganesh_native = ganesh / "nativeJsMain/cpp"
    includes = [common / "include", native, ganesh / "commonMain/cpp/common/include", ganesh_native, skia]
    includes += [skia / f"include/{name}" for name in ("", "core", "gpu", "effects", "pathops", "utils", "codec", "svg")]
    includes += [skia / f"modules/{name}/include" for name in ("skparagraph", "skshaper", "skunicode", "svg")]
    includes += [skia / name for name in ("modules/jsonreader", "third_party/icu",
                                         "third_party/externals/harfbuzz/src", "third_party/externals/icu/source/common")]
    flags = ["--target=aarch64-linux-ohos", f"--sysroot={sdk / 'sysroot'}", "-std=c++20", "-O2", "-fPIC",
             "-mno-outline-atomics", "-fno-exceptions", "-fno-rtti", "-fvisibility=hidden", "-fvisibility-inlines-hidden"]
    defines = ["NDEBUG", "SK_ALLOW_STATIC_GLOBAL_INITIALIZERS=1", "SK_FORCE_DISTANCE_FIELD_TEXT=0",
               "SK_GAMMA_APPLY_TO_A8", "SK_GAMMA_SRGB", "SK_SCALAR_TO_FLOAT_EXCLUDED", "SK_SUPPORT_GPU=1",
               "SK_GANESH", "SK_GL", "SK_VULKAN", "SK_SHAPER_HARFBUZZ_AVAILABLE", "SK_UNICODE_AVAILABLE", "SK_SHAPER_UNICODE_AVAILABLE",
               "SK_USING_THIRD_PARTY_ICU", "U_DISABLE_RENAMING=0", "U_DISABLE_VERSION_SUFFIX=1",
               "U_HAVE_LIB_SUFFIX=1", "U_LIB_SUFFIX_C_NAME=_skiko"]
    flags += [f"-D{define}" for define in defines]
    flags += [f"-I{directory}" for directory in includes]
    sources = sorted(file for folder in (common, native, ganesh_native) for file in folder.rglob("*")
                     if file.suffix in (".cc", ".cpp") and file.name != "FontMgrDefaultFactory.cc")
    sources += sorted((adaptation / "src/harmonyMain/cpp").glob("*.cc"))
    sources.append(vulkan_window_source)
    bridge = output / "bridges"
    bridge.mkdir(exist_ok=True)
    clang = sdk / "llvm/bin" / ("clang++.exe" if os.name == "nt" else "clang++")
    skottie_includes = [f"-I{skia / f'modules/{name}/include'}" for name in ("skottie", "sksg")]

    def compile_source(job):
        group, index, source = job
        obj = bridge / f"{group}-{index}-{source.stem}.o"
        extra_includes = skottie_includes if group == "skottie" else []
        run([clang, *flags, *extra_includes, "-c", source, "-o", obj])
        return obj.relative_to(output).as_posix()

    skottie_sources = sorted((skiko / "skiko-skottie/src/nativeJsMain/cpp").rglob("*.cc"))
    if not skottie_sources:
        raise RuntimeError("Missing upstream Skottie C++ bridges")
    with ThreadPoolExecutor(max_workers=workers) as executor:
        core = list(executor.map(compile_source, (("skiko", index, source) for index, source in enumerate(sources))))
        skottie = list(executor.map(compile_source, (("skottie", index, source) for index, source in enumerate(skottie_sources))))
        return core, skottie


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for arg in ("skiko", "adaptation", "cache", "sdk", "output", "vulkan_window_source"):
        parser.add_argument(arg, type=Path)
    parser.add_argument("workers", type=int)
    parser.add_argument("--offline", action="store_true")
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    skia, gn = prepare_skia(args.skiko, args.cache, args.offline, args.output)
    archives, skottie_archives = skia_archives(skia, gn, args.sdk, args.output, args.workers)
    objects, skottie_objects = skiko_objects(skia, args.skiko, args.adaptation, args.sdk, args.output, args.vulkan_window_source, args.workers)
    archiver = args.sdk / "llvm/bin" / ("llvm-ar.exe" if os.name == "nt" else "llvm-ar")

    for name, libraries, bridges in (("skiko", archives, objects), ("skottie", skottie_archives, skottie_objects)):
        temporary = f"librachel_{name}.tmp.a"
        mri = [f"CREATE {temporary}", *(f"ADDLIB {lib}" for lib in libraries),
               *(f"ADDMOD {obj}" for obj in bridges), "SAVE", "END", ""]
        run([archiver, "-M"], args.output, input="\n".join(mri))
        (args.output / temporary).replace(args.output / f"librachel_{name}.a")


if __name__ == "__main__":
    main()
