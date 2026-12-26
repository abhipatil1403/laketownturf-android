"""Package a trusted debug build on Windows with the Firebase-registered local key."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
APP = "com.example.laketownturf"
PIN = "a2a73dbf78c491b79790bff361486acc87b986c0"
TOOLS = Path.home() / "AppData/Local/Android/Sdk/build-tools/36.0.0"
KEY = Path.home() / ".android/debug.keystore"
ASSETS = ROOT / "app/src/main/assets"
OUT = ROOT / "build/verified"
SIGNER = ["java", "-jar", TOOLS / "lib/apksigner.jar"]


def run(*args):
    return subprocess.check_output(args, text=True, errors="replace")


def check(condition, message):
    if not condition:
        raise SystemExit(message)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", type=Path, default=ROOT / "app/build/outputs/apk/debug/app-debug.apk")
    parser.add_argument("--sha256", help="Trusted CI checksum, mandatory for external builds")
    args = parser.parse_args()
    if args.input != parser.get_default("input") or args.sha256:
        check(hashlib.sha256(args.input.read_bytes()).hexdigest() == args.sha256,
              "Input does not match the expected CI checksum")
    run(*SIGNER, "verify", args.input)
    check(run(TOOLS / "aapt2.exe", "dump", "badging", args.input).startswith("package: name='" + APP + "'"),
          "Wrong Android application ID")
    config = json.loads((ROOT / "app/google-services.json").read_text(encoding="utf-8-sig"))
    registrations = [oauth.get("android_info") for c in config["client"] for oauth in c.get("oauth_client", [])]
    check(any(a and a["package_name"] == APP and a["certificate_hash"].lower() == PIN for a in registrations),
          "Pinned local certificate missing from Firebase Android OAuth clients")
    assets = {"assets/" + f.relative_to(ASSETS).as_posix(): f for f in ASSETS.rglob("*.webp")}
    check(sum(k.startswith("assets/badges/") for k in assets) >= 12, "Missing badge images")
    OUT.mkdir(exist_ok=True, parents=True)
    with tempfile.TemporaryDirectory(dir=OUT) as tmp:
        raw, aligned, signed = [Path(tmp) / n for n in ("raw.apk", "aligned.apk", "LakeTownTurf.apk")]
        with zipfile.ZipFile(args.input) as src, zipfile.ZipFile(raw, "w") as dst:
            for item in src.infolist():
                name = item.filename
                if name in assets or (name.startswith("META-INF/") and name.count("/") == 1 and
                        (name == "META-INF/MANIFEST.MF" or name.endswith((".SF", ".RSA", ".DSA", ".EC")))):
                    continue
                dst.writestr(name, src.read(item), compress_type=item.compress_type)
            for name, file in assets.items():
                dst.write(file, name)
        align = TOOLS / "zipalign.exe"
        run(align, "-P", "16", "4", raw, aligned)
        run(*SIGNER, "sign", "--ks", KEY, "--ks-key-alias", "androiddebugkey", "--ks-pass", "pass:android",
            "--key-pass", "pass:android", "--out", signed, aligned)
        run(align, "-c", "-P", "16", "4", signed)
        cert = run(*SIGNER, "verify", "--print-certs", signed)
        check("Signer #1 certificate SHA-1 digest: " + PIN in cert, "Unexpected APK signer")
        with zipfile.ZipFile(args.input) as src, zipfile.ZipFile(signed) as result:
            check(result.testzip() is None, "APK integrity check failed")
            for name, file in assets.items():
                check(result.read(name) == file.read_bytes(), "Asset mismatch " + name)
            for name in src.namelist():
                if name not in assets and not name.startswith("META-INF/"):
                    check(src.read(name) == result.read(name), "Unexpected content change " + name)
        archive = Path(tmp) / "LakeTownTurf-Verified-Badges.zip"
        with zipfile.ZipFile(archive, "w", zipfile.ZIP_DEFLATED) as output:
            output.write(signed, signed.name)
        signed.replace(OUT / signed.name)
        archive.replace(OUT / archive.name)
        print(cert, len(assets), "assets verified", OUT / archive.name)


if __name__ == "__main__":
    main()
