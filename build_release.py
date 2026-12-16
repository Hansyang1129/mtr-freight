#!/usr/bin/env python3
"""Build and verify all MTR Freight release jars (5 MC versions x Fabric/Forge).

Usage:
    python build_release.py                             # all 10 targets
    python build_release.py --only 1.20.1               # both loaders for one MC version
    python build_release.py --only 1.20.1:fabric        # one loader for one MC version
    python build_release.py --only forge                # all Forge targets
    python build_release.py --out dist/dev              # custom output directory

MTR jars are read from _mtrbuild/_mtr_jars (or --mtr-jars / -Pmtr_jars_dir).
MTRFares jars are read from libs/mtrfares/.
"""

import argparse
import hashlib
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import tomllib
import zipfile

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")

ROOT = os.path.dirname(os.path.abspath(__file__))
MC_VERSIONS = ["1.18.2", "1.19.2", "1.19.4", "1.20.1", "1.20.4"]
PLATFORMS = ["fabric", "forge"]
TARGETS = [(mc, loader) for loader in PLATFORMS for mc in MC_VERSIONS]
TARGETS.sort(key=lambda item: (MC_VERSIONS.index(item[0]), PLATFORMS.index(item[1])))
FORGE_LOADER_MAJOR = {"1.18.2": 40, "1.19.2": 43, "1.19.4": 45, "1.20.1": 47, "1.20.4": 49}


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


def run_build(mc, loader, version, extra_props):
    gradlew = os.path.join(ROOT, "gradlew.bat" if os.name == "nt" else "gradlew")
    args = ["clean", "build", "-Pmc_version=" + mc, "--console=plain"]
    if loader == "forge":
        args = ["-p", "forge"] + args
    for key, value in extra_props.items():
        if value:
            args.append("-P%s=%s" % (key, value))
    cmd = [gradlew] + args
    if os.name == "nt":
        cmd = ["cmd", "/c"] + cmd
    print("\n=== Building %s/%s: %s" % (mc, loader, " ".join(cmd)))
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
    for line in process.stdout:
        print(line, end="")
    code = process.wait()
    if code != 0:
        print("\n[%s/%s] Gradle build failed (exit %d)" % (mc, loader, code))
        return False
    return True


def verify_common(archive, names, jar_path, version):
    errors = []
    if "cn/nansai/mtrfreight/MtrFreight.class" not in names:
        errors.append("main bootstrap class not packaged")
    if "cn/nansai/mtrfreight/fare/MtrFaresFareProvider.class" not in names:
        errors.append("MTRFares provider class not packaged")
    if "mtrfreight.mixins.json" not in names:
        errors.append("mtrfreight.mixins.json not packaged")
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


def verify_fabric(archive, names, jar_path, mc, version):
    errors = verify_common(archive, names, jar_path, version)
    if "fabric.mod.json" not in names:
        errors.append("missing fabric.mod.json")
    else:
        meta = json.loads(archive.read("fabric.mod.json").decode("utf-8"))
        if meta.get("id") != "mtr-freight":
            errors.append("unexpected Fabric mod id: %r" % meta.get("id"))
        if meta.get("version") != version:
            errors.append("version mismatch: %r != %r" % (meta.get("version"), version))
        depends = meta.get("depends", {})
        if depends.get("minecraft") != mc:
            errors.append("minecraft dependency mismatch: %r != %r" % (depends.get("minecraft"), mc))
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
        entrypoints = meta.get("entrypoints", {})
        if "cn.nansai.mtrfreight.fabric.MtrFreightFabric" not in entrypoints.get("main", []):
            errors.append("Fabric main entrypoint missing")
        if "cn.nansai.mtrfreight.fabric.MtrFreightFabricClient" not in entrypoints.get("client", []):
            errors.append("Fabric client entrypoint missing")
        if mc == "1.18.2" and meta.get("accessWidener") != "mtr-freight-1.18.2.accesswidener":
            errors.append("1.18.2 access widener missing from metadata")
        if mc == "1.18.2" and "mtr-freight-1.18.2.accesswidener" not in names:
            errors.append("1.18.2 access widener file not packaged")
    if "fabric.mod.json" not in names:
        pass
    if "META-INF/mods.toml" in names:
        errors.append("Forge metadata unexpectedly packaged in Fabric jar")
    return errors


def verify_forge(archive, names, jar_path, mc, version):
    errors = verify_common(archive, names, jar_path, version)
    if "META-INF/mods.toml" not in names:
        errors.append("missing META-INF/mods.toml")
    else:
        meta = tomllib.loads(archive.read("META-INF/mods.toml").decode("utf-8"))
        mods = meta.get("mods", [])
        if not mods:
            errors.append("mods.toml has no [[mods]] entry")
        else:
            mod = mods[0]
            if mod.get("modId") != "mtrfreight":
                errors.append("unexpected Forge modId: %r" % mod.get("modId"))
            if mod.get("version") != version:
                errors.append("Forge version mismatch: %r != %r" % (mod.get("version"), version))
        loader_range = meta.get("loaderVersion", "")
        expected_loader = "[%d,)" % FORGE_LOADER_MAJOR[mc]
        if loader_range != expected_loader:
            errors.append("loaderVersion mismatch: %r != %r" % (loader_range, expected_loader))
        deps = meta.get("dependencies", {}).get("mtrfreight", [])
        by_id = {d.get("modId"): d for d in deps}
        if "minecraft" not in by_id or by_id["minecraft"].get("versionRange") != "[%s]" % mc:
            errors.append("Forge minecraft dependency mismatch: %r" % by_id.get("minecraft"))
        if "mtr" not in by_id or by_id["mtr"].get("versionRange") != "[4.0.4,4.1)":
            errors.append("Forge mtr dependency mismatch: %r" % by_id.get("mtr"))
        if "mtrfares" not in by_id or by_id["mtrfares"].get("versionRange") != "[1.2.2,)":
            errors.append("Forge mtrfares dependency mismatch: %r" % by_id.get("mtrfares"))
    if "cn/nansai/mtrfreight/forge/MtrFreightForge.class" not in names:
        errors.append("Forge entrypoint class not packaged")
    if "cn/nansai/mtrfreight/platform/Platform.class" not in names:
        errors.append("Forge Platform class not packaged")
    manifest_name = "META-INF/MANIFEST.MF"
    if manifest_name not in names:
        errors.append("missing MANIFEST.MF")
    else:
        manifest = archive.read(manifest_name).decode("utf-8", "replace")
        if "mtrfreight.mixins.json" not in manifest:
            errors.append("MixinConfigs missing from Forge manifest")
    if "fabric.mod.json" in names:
        errors.append("Fabric metadata unexpectedly packaged in Forge jar")
    if not any("refmap" in n for n in names):
        errors.append("mixin refmap not packaged in Forge jar")
    return errors


def verify_jar(jar_path, mc, loader, version):
    errors = []
    with zipfile.ZipFile(jar_path, "r") as archive:
        names = set(archive.namelist())
        if loader == "fabric":
            errors = verify_fabric(archive, names, jar_path, mc, version)
        else:
            errors = verify_forge(archive, names, jar_path, mc, version)
    return errors


def select_targets(selector):
    if not selector:
        return list(TARGETS)
    selected = []
    for raw in selector.split(","):
        item = raw.strip()
        if not item:
            continue
        if ":" in item:
            mc, loader = item.split(":", 1)
            candidates = [(mc.strip(), loader.strip())]
        elif item in MC_VERSIONS:
            candidates = [(item, l) for l in PLATFORMS]
        elif item in PLATFORMS:
            candidates = [(m, item) for m in MC_VERSIONS]
        else:
            candidates = [item]
        for mc, loader in candidates:
            if mc not in MC_VERSIONS or loader not in PLATFORMS:
                raise ValueError("Unknown target: %s:%s" % (mc, loader))
            if (mc, loader) not in selected:
                selected.append((mc, loader))
    return selected


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--only", default="", help="targets: mc, mc:loader, or loader (comma separated)")
    parser.add_argument("--out", default="", help="output directory (default: dist/<version>)")
    parser.add_argument("--mtr-jars", default="", help="directory containing MTR-<loader>-4.0.4+<mc>.jar")
    args = parser.parse_args()

    props = read_properties(os.path.join(ROOT, "gradle.properties"))
    version = props.get("mod_version", "0.3.1")
    try:
        selected = select_targets(args.only)
    except ValueError as exc:
        print(str(exc))
        return 2
    if not selected:
        print("No targets selected")
        return 2

    out_dir = args.out or os.path.join(ROOT, "dist", version)
    os.makedirs(out_dir, exist_ok=True)
    extra_props = {}
    if args.mtr_jars:
        extra_props["mtr_jars_dir"] = os.path.abspath(args.mtr_jars)

    results = []
    checksums = []
    for mc, loader in selected:
        if not run_build(mc, loader, version, extra_props):
            results.append((mc, loader, "BUILD-FAIL", None))
            continue
        if loader == "fabric":
            built_jar = os.path.join(ROOT, "build", "libs", "mtr-freight-%s-%s-fabric.jar" % (version, mc))
        else:
            built_jar = os.path.join(ROOT, "forge", "build", "libs", "mtr-freight-%s-%s-forge.jar" % (version, mc))
        if not os.path.isfile(built_jar):
            print("[%s/%s] expected jar not found: %s" % (mc, loader, built_jar))
            results.append((mc, loader, "MISSING-JAR", None))
            continue
        errors = verify_jar(built_jar, mc, loader, version)
        if errors:
            print("[%s/%s] verification failed:" % (mc, loader))
            for error in errors:
                print("  - " + error)
            results.append((mc, loader, "VERIFY-FAIL", None))
            continue
        final_jar = os.path.join(out_dir, os.path.basename(built_jar))
        shutil.copy2(built_jar, final_jar)
        digest = sha256_file(final_jar)
        checksums.append((digest, os.path.basename(final_jar)))
        print("[%s/%s] OK  %s  sha256=%s" % (mc, loader, os.path.basename(final_jar), digest))
        results.append((mc, loader, "OK", final_jar))

    if checksums:
        sums_path = os.path.join(out_dir, "SHA256SUMS.txt")
        with open(sums_path, "w", encoding="utf-8", newline="\n") as handle:
            for digest, name in checksums:
                handle.write("%s  %s\n" % (digest, name))

    print("\n=== Summary ===")
    ok = 0
    for mc, loader, status, _ in results:
        print("  %-7s %-6s %s" % (mc, loader, status))
        if status == "OK":
            ok += 1
    print("Passed %d / %d target(s). Output: %s" % (ok, len(results), out_dir))
    return 0 if ok == len(results) and len(results) > 0 else 1


if __name__ == "__main__":
    sys.exit(main())
