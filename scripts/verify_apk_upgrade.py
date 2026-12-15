"""Check signed Lumen APK compatibility before a release is published."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess

# Public release certificate verified against v0.9.28. Lumen's updater compares signer sets.
RELEASE_CERTIFICATE = "a52f005db1847241bc6dd61e6f3fe67a760c2989038d028a62034cd059bb3069"
PACKAGE = "com.seerflix.tv"


def inspect_apk(path, tools):
    checksum = path.with_suffix(".apk.sha256").read_text().strip().split()
    if checksum != [hashlib.sha256(path.read_bytes()).hexdigest(), path.name]:
        raise ValueError(f"{path.name} does not match its checksum asset")

    signer_info = subprocess.check_output(
        [tools / "apksigner", "verify", "--print-certs", path], text=True
    )
    signers = re.findall(r"^Signer #\d+ certificate SHA-256 digest: (\w+)$", signer_info, re.M)
    if signers != [RELEASE_CERTIFICATE]:
        raise ValueError(f"{path.name} has an unexpected signing certificate")

    manifest = subprocess.check_output([tools / "aapt", "dump", "badging", path], text=True)
    attributes = dict(re.findall(r"(\w+)='([^']*)'", manifest.splitlines()[0]))
    if attributes["name"] != PACKAGE or "application-debuggable" in manifest.splitlines():
        raise ValueError(f"{path.name} is not a production Lumen package")
    return attributes["versionName"], int(attributes["versionCode"])


def verify(previous, candidate, tools):
    old_name, old_code = inspect_apk(previous, tools)
    new_name, new_code = inspect_apk(candidate, tools)
    if candidate.name != f"lumen-tv-v{new_name}.apk":
        raise ValueError("The release asset name does not match the APK version")
    if new_code <= old_code or version(new_name) <= version(old_name):
        raise ValueError("Both versionCode and versionName must increase for stable upgrades")
    print(f"Verified {PACKAGE} release signature and metadata: {old_name} ({old_code}) -> {new_name} ({new_code})")


def version(name):
    if not re.fullmatch(r"\d+\.\d+\.\d+", name):
        raise ValueError(f"Expected a stable release version, got {name}")
    return tuple(map(int, name.split(".")))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("previous", type=Path)
    parser.add_argument("candidate", type=Path)
    options = parser.parse_args()
    verify(options.previous, options.candidate, Path(os.environ["ANDROID_HOME"]) / "build-tools" / "35.0.0")
