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
ASSETS = ROOT / "apps/android/app/src/main/assets"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def review_gaps(catalog: dict, today: date, now: datetime) -> list[str]:
    issues = []
    if catalog["status"] not in {"reviewed", "published"}:
        issues.append("Catalog status is " + catalog["status"])
    if not datetime.fromisoformat(catalog["created_at"]) <= now < datetime.fromisoformat(catalog["expires_at"]):
        issues.append("Catalog is outside its validity period")
    for section in ("sources", "procedures", "templates"):
        items = catalog[section]
        missing = sum(item.get("review_status") != "reviewed" for item in items)
        if not items:
            issues.append(f"{section}: empty section")
        elif missing:
            issues.append(f"{section}: {missing} of {len(items)} lack review")
        if section != "templates":
            expired = sum(not item.get("next_review") or date.fromisoformat(item["next_review"]) <= today
                          for item in items)
            if expired:
                issues.append(f"{section}: {expired} missing or overdue review dates")
        for item in items:
            if section == "sources":
                if ((item.get("effective_from") and date.fromisoformat(item["effective_from"]) > today) or
                        (item.get("effective_to") and date.fromisoformat(item["effective_to"]) <= today)):
                    issues.append("Source outside its effective period: " + item["id"])
            elif not item.get("source_ids"):
                issues.append("Missing evidence: " + item["id"])
    return issues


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
