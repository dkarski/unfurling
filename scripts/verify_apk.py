#!/usr/bin/env python3
"""Verify identity, version, alignment and expected signing certificate without installing an APK."""
import argparse, re, subprocess
from pathlib import Path

def verify(apk, certificate, package, version, code):
    expected = certificate.replace(":", "").lower()
    if not re.fullmatch(r"[0-9a-f]{64}", expected):
        raise ValueError("Expected certificate must be a SHA-256 fingerprint")
    subprocess.run(["zipalign", "-c", "-p", "4", str(apk)], check=True, capture_output=True)
    signed = subprocess.check_output(["apksigner", "verify", "--print-certs", str(apk)], text=True)
    actual = re.search(r"Signer #1 certificate SHA-256 digest: ([0-9a-fA-F]{64})", signed)
    if not actual or actual.group(1).lower() != expected:
        raise ValueError("Signing certificate mismatch")
    line = subprocess.check_output(["aapt2", "dump", "badging", str(apk)], text=True).splitlines()[0]
    fields = dict(re.findall(r"(\w+)='([^']*)'", line))
    if (fields.get("name"), fields.get("versionName"), fields.get("versionCode")) != (package, version, str(code)):
        raise ValueError("APK package/version mismatch")
    return {"package": package, "versionName": version, "versionCode": code, "certificateSHA256": expected}

if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("apk", type=Path)
    p.add_argument("--expected-cert", required=True)
    p.add_argument("--package", default="dev.dkarski.unfurling")
    p.add_argument("--version", default=(Path(__file__).resolve().parents[1] / "version.txt").read_text().strip())
    p.add_argument("--code", type=int)
    a = p.parse_args()
    v = [int(x) for x in a.version.split("-")[0].split(".")]
    if len(v) != 3 or any(x < 0 for x in v) or v[1] >= 1000 or v[2] >= 1000:
        p.error("Version must contain valid X.Y.Z")
    print(verify(a.apk, a.expected_cert, a.package, a.version, a.code if a.code is not None else v[0]*1000000+v[1]*1000+v[2]))
