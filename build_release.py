#!/usr/bin/env python3
"""Build and verify MTR Freight Fabric release jars for all supported targets.

Usage:
    python build_release.py                 # all five Fabric targets
    python build_release.py --only 1.20.1   # one or more, comma separated
    python build_release.py --out dist/dev  # custom output directory

MTR jars are read from libs/ (if present) or --mtr-jars / -Pmtr_jars_dir.
MTRFares jars are read from libs/mtrfares/ or --mtrfares-jars.
"""

import argparse
import hashlib
import json
import os
import shutil
import struct
import subprocess
import sys
import zipfile

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")

ROOT = os.path.dirname(os.path.abspath(__file__))
TARGETS = ["1.18.2", "1.19.2", "1.19.4", "1.20.1", "1.20.4"]
MTR_VERSION = "4.0.4"
MTRFARES_VERSION = "1.2.2"


def read_properties(path):
    props = {}
    with open(path, "r", encoding="utf-8") as handle:
        for raw in handle:
            line = raw.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            key, value = line.split("=", 1)
            props[key.strip()] = value.strip()
    return props


def sha256_file(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def run_build(target, extra_props):
    gradlew = os.path.join(ROOT, "gradlew.bat" if os.name == "nt" else "gradlew")
    cmd = [gradlew, "clean", "build", "-Pmc_version=" + target, "--console=plain"]
    for key, value in extra_props.items():
        if value:
            cmd.append("-P%s=%s" % (key, value))
    if os.name == "nt":
        cmd = ["cmd", "/c"] + cmd
    print("\n=== Building %s: %s" % (target, " ".join(cmd)))
    process = subprocess.Popen(
        cmd,
        cwd=ROOT,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        encoding="utf-8",
        errors="replace",
        shell=False,
    )
    lines = []
    for line in process.stdout:
        lines.append(line.rstrip("\n"))
        print(line, end="")
    code = process.wait()
    if code != 0:
        print("\n[%s] Gradle build failed (exit %d)" % (target, code))
        return False
    return True


def verify_jar(jar_path, target, version):
    errors = []
    with zipfile.ZipFile(jar_path, "r") as archive:
        names = set(archive.namelist())
        if "fabric.mod.json" not in names:
            errors.append("missing fabric.mod.json")
        else:
            meta = json.loads(archive.read("fabric.mod.json").decode("utf-8"))
            if meta.get("id") != "mtr-freight":
                errors.append("unexpected mod id: %r" % meta.get("id"))
            if meta.get("version") != version:
                errors.append("version mismatch: %r != %r" % (meta.get("version"), version))
            depends = meta.get("depends", {})
            if depends.get("minecraft") != target:
                errors.append("minecraft dependency mismatch: %r != %r" % (depends.get("minecraft"), target))
            if depends.get("mtr") != ">=4.0.4 <4.1":
                errors.append("mtr dependency mismatch: %r" % depends.get("mtr"))
            if depends.get("mtrfares") != ">=1.2.2":
                errors.append("mtrfares dependency mismatch: %r" % depends.get("mtrfares"))
            if "fabric-api" not in depends:
                errors.append("missing fabric-api dependency")
            mixins = meta.get("mixins") or []
            configs = [m.get("config") if isinstance(m, dict) else m for m in mixins]
            if "mtrfreight.mixins.json" not in configs:
                errors.append("mixin config missing in metadata")
        if "mtrfreight.mixins.json" not in names:
            errors.append("mtrfreight.mixins.json not packaged")
        if "cn/nansai/mtrfreight/MtrFreight.class" not in names:
            errors.append("main entrypoint class not packaged")
        if "cn/nansai/mtrfreight/fare/MtrFaresFareProvider.class" not in names:
            errors.append("MTRFares provider class not packaged")
        class_count = 0
        for name in names:
            if not name.endswith(".class"):
                continue
            class_count += 1
            data = archive.read(name)
            if len(data) < 8 or data[:4] != b"\xca\xfe\xba\xbe":
                errors.append("invalid class header: " + name)
                break
            major = struct.unpack(">H", data[6:8])[0]
            if major != 61:
                errors.append("class %s has major version %d (expected 61 / Java 17)" % (name, major))
                break
        if class_count == 0:
            errors.append("no classes in jar")
    return errors


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--only", default="", help="comma-separated MC versions, e.g. 1.20.1 or 1.20.1,1.20.4")
    parser.add_argument("--out", default="", help="output directory (default: dist/<version>)")
    parser.add_argument("--mtr-jars", default="", help="directory containing MTR-fabric-4.0.4+<mc>.jar")
    parser.add_argument("--mtrfares-jars", default="", help="directory containing MTRFares-1.2.2-<mc>Fabric.jar")
    args = parser.parse_args()

    props = read_properties(os.path.join(ROOT, "gradle.properties"))
    version = props.get("mod_version", "0.3.0")
    selected = TARGETS
    if args.only:
        selected = [item.strip() for item in args.only.split(",") if item.strip()]
        unknown = [mc for mc in selected if mc not in TARGETS]
        if unknown:
            print("Unknown target(s): " + ", ".join(unknown))
            return 2

    out_dir = args.out or os.path.join(ROOT, "dist", version)
    os.makedirs(out_dir, exist_ok=True)

    extra_props = {}
    if args.mtr_jars:
        extra_props["mtr_jars_dir"] = os.path.abspath(args.mtr_jars)
    if args.mtrfares_jars:
        extra_props["mtrfares_jars_dir"] = os.path.abspath(args.mtrfares_jars)

    results = []
    checksums = []
    for target in selected:
        if not run_build(target, extra_props):
            results.append((target, "BUILD-FAIL", None))
            continue
        built_jar = os.path.join(ROOT, "build", "libs", "mtr-freight-%s-%s-fabric.jar" % (version, target))
        if not os.path.isfile(built_jar):
            print("[%s] expected jar not found: %s" % (target, built_jar))
            results.append((target, "MISSING-JAR", None))
            continue
        errors = verify_jar(built_jar, target, version)
        if errors:
            print("[%s] verification failed:" % target)
            for error in errors:
                print("  - " + error)
            results.append((target, "VERIFY-FAIL", None))
            continue
        final_jar = os.path.join(out_dir, os.path.basename(built_jar))
        shutil.copy2(built_jar, final_jar)
        digest = sha256_file(final_jar)
        checksums.append((digest, os.path.basename(final_jar)))
        print("[%s] OK  %s  sha256=%s" % (target, os.path.basename(final_jar), digest))
        results.append((target, "OK", final_jar))

    if checksums:
        sums_path = os.path.join(out_dir, "SHA256SUMS.txt")
        with open(sums_path, "w", encoding="utf-8", newline="\n") as handle:
            for digest, name in checksums:
                handle.write("%s  %s\n" % (digest, name))

    print("\n=== Summary ===")
    ok = 0
    for target, status, _ in results:
        print("  %-7s %s" % (target, status))
        if status == "OK":
            ok += 1
    print("Passed %d / %d target(s). Output: %s" % (ok, len(results), out_dir))
    return 0 if ok == len(results) and len(results) > 0 else 1


if __name__ == "__main__":
    sys.exit(main())
