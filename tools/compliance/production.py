"""Additional production evidence for the already inspected release bundle."""
from __future__ import annotations

import argparse
from datetime import date, datetime, timezone
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))
from tools.catalog_build.review_policy import review_gaps

ASSETS = ROOT / "apps/android/app/src/main/assets"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def check_production(args: argparse.Namespace, xml: bytes, catalog: dict, meta: dict) -> list[str]:
    manifest = ET.fromstring(xml)
    issues = []
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", manifest.get(ANDROID + "versionName", "")):
        issues.append("Expected a stable three-part app version")
    if meta["min_app_version"] > int(manifest.get(ANDROID + "versionCode", "0")):
        issues.append("Catalog requires a newer app")
    # Use the same time zone database as the JVM suite, including on Windows.
    command = ["java", "-Xmx128m", str(Path(__file__).with_name("CheckUpload.java"))]
    fingerprint = (args.upload_certificate_sha256 or "").replace(":", "")
    if re.fullmatch("[0-9a-fA-F]{64}", fingerprint):
        command.extend((str(args.bundle), fingerprint))
    else:
        issues.append("Provide the approved SHA-256 upload certificate fingerprint")
    upload = subprocess.run(command, capture_output=True, text=True)
    if upload.returncode:
        issues.append("Upload signature or certificate check failed")
    if not upload.stdout.strip():
        raise SystemExit("Cannot read the Athens date from the release JDK")
    issues.extend(review_gaps(catalog, date.fromisoformat(upload.stdout.strip()), datetime.now(timezone.utc)))
    if catalog["status"] in {"reviewed", "published"}:
        # Bind the actual distribution files to the same legal reader as the source tree.
        checked = subprocess.run([sys.executable, str(ROOT / "tools/catalog_build/build_catalog.py"),
                                  "--verify-only"], capture_output=True)
        if checked.returncode:
            issues.append("Catalog does not match the reviewed source and translations")
    if meta["signature"] == "UNSIGNED_DRAFT_BUILD" or meta["key_id"] == "unsigned-draft":
        issues.append("Catalog has no production signature")
    if not (ASSETS / "catalog_public.b64").is_file():
        issues.append("No public catalog key in the bundle")
    if not args.catalog_public_key:
        issues.append("Provide the independently retained catalog public key")
    elif subprocess.run([sys.executable, str(ROOT / "tools/catalog_build/verify_signature.py"),
                              "--catalog", str(ASSETS / "catalog.json"),
                              "--manifest", str(ASSETS / "catalog_manifest.json"),
                              "--public-key", str(args.catalog_public_key), "--require-pin"],
                             capture_output=True).returncode != 0:
        issues.append("Catalog signature or verification key did not match")
    for path in [ROOT / "LICENSE", ROOT / "SECURITY.md", ROOT / "docs/PRIVACY_POLICY_EL_EN.md",
                 ROOT / "licenses/LICENSING.md", ROOT / "licenses/EULA_EL.md", ROOT / "licenses/EULA_EN.md"]:
        if re.search(r"\[(LEGAL_ENTITY_OR_OWNER_NAME|REGISTERED_ADDRESS|LEGAL_CONTACT_EMAIL|"
                     r"SECURITY_CONTACT_EMAIL|EFFECTIVE_DATE)\]", path.read_text(encoding="utf-8")):
            issues.append(f"Unresolved publisher details in {path.name}")
    return issues
