#!/usr/bin/env python3
"""Unified compliance gate for MyRightsGR / Δικαιώματα.

Checks:
1. License allowlist/denylist policy & data reuse_status rules
2. Zero mandatory cost / zero backend / zero telemetry policy
3. Personal-data / secret leak scan (emails, private keys, AMKA, local paths)
4. Catalog & model registry schema/integrity verification
"""
from __future__ import annotations

import json
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
POLICY_PATH = ROOT / "licenses" / "license-policy.json"

ALLOWED_PUBLIC_DOMAINS = {
    "example.com",
    "example.org",
    "example.invalid",
    "users.noreply.github.com",
    "synigoroskatanaloti.gr",
    "eett.gr",
    "dpa.gr",
    "hli.gov.gr",
    "raaey.gr",
    "hobis.gr",
    "synigoros.gr",
    "efet.gr",
    "hcaa.gov.gr",
    "eccgreece.gr",
    "aead.gr",
    "aaeapk.gr",
    "aade.gr",
    "efka.gov.gr",
    "mitos.gov.gr",
}

INTERNET_PERMISSION = "android.permission.INTERNET"

FORBIDDEN_TEXT_PATTERNS = [
    # Invisible backspace is not a regex word boundary, even in a Kotlin raw string.
    (re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]"), "invisible_control_character"),
    (re.compile(r"-----BEGIN (?:OPENSSH |RSA |EC |DSA )?PRIVATE KEY-----"), "private_key"),
    (re.compile(r"(?i)(?:storePassword|keyPassword)\s*=\s*[\"'][^\"']+[\"']"), "hardcoded_keystore_password"),
    (re.compile(r"(?i)\b(firebase-analytics|google-analytics|mixpanel|amplitude|sentry-android|segment\.com|appsflyer|adjust\.com|openai\.com|api\.anthropic\.com)\b"), "forbidden_cloud_or_telemetry_sdk"),
    (re.compile(re.escape(INTERNET_PERMISSION), re.I), "unexpected_internet_permission"),
    (re.compile(r"(?i)android:allowBackup\s*=\s*\"true\""), "allow_backup_enabled"),
    (re.compile(r"(?i)(?:C:\\Users\\|/home/)[a-zA-Z0-9._-]+"), "local_user_path_leak"),
]

EMAIL_RE = re.compile(r"[a-zA-Z0-9._%+-]+@([a-zA-Z0-9.-]+\.[a-zA-Z]{2,})")

SKIP_DIRS = {".git", ".gradle", "build", "__pycache__", ".venv", "venv", "out", "dist", ".idea"}
SKIP_EXTS = {".png", ".jpg", ".jpeg", ".webp", ".pdf", ".db", ".sqlite", ".jar", ".zip", ".apk", ".aab"}


# Crash reporting is the only permitted Firebase feature. Keep the reviewed
# transitive graph explicit, including the measurement interface, not Analytics.
FIREBASE = {
    "com.google.firebase:firebase-annotations:18.0.0",
    "com.google.firebase:firebase-bom:35.3.0",
    "com.google.firebase:firebase-common:23.0.0",
    "com.google.firebase:firebase-components:20.0.0",
    "com.google.firebase:firebase-config-interop:17.0.0",
    "com.google.firebase:firebase-crashlytics:21.1.1",
    "com.google.firebase:firebase-datatransport:21.0.0",
    "com.google.firebase:firebase-encoders-json:19.0.0",
    "com.google.firebase:firebase-encoders-proto:17.0.0",
    "com.google.firebase:firebase-encoders:18.0.0",
    "com.google.firebase:firebase-installations-interop:18.0.0",
    "com.google.firebase:firebase-installations:20.0.1",
    "com.google.firebase:firebase-measurement-connector:20.0.1",
    "com.google.firebase:firebase-sessions:4.0.3",
}


def workspace_files(root: Path = ROOT):
    # Prune scratch trees before walking them. Android intermediates can
    # contain thousands of files and private multi-GB test packs.
    def fail(error):
        raise error

    for folder, directories, files in root.walk(on_error=fail):
        directories[:] = [name for name in directories if name not in SKIP_DIRS]
        for name in files:
            path = folder / name
            if path.is_file():
                yield path


def scan_leaks_and_zero_cost() -> list[str]:
    issues: list[str] = []
    tracking = subprocess.run(["git", "ls-files", "-z", "--", "google-services.json", "**/google-services.json"],
                              cwd=ROOT, capture_output=True)
    if tracking.returncode or tracking.stdout:
        issues.append("[private_google_configuration] inspect the Git index")
    archive = subprocess.run(
        ["git", "ls-files", "-z", "--", ":(icase)*.mrg", ":(icase)*VerifiedLaws.csv", ":(icase)*LawsGR.sqlite3*",
         ":(icase)*.litertlm", ":(icase)*.gguf", ":(icase)*.safetensors", ":(icase)*.onnx",
         "apps/android/playpacks/build/", ":(icase)*.apks"],
        cwd=ROOT, capture_output=True,
    )
    if archive.returncode or archive.stdout:
        issues.append("[private_archive_or_model] inspect the Git index")
    # Keep workstation-specific terms private. Never echo matched text in CI logs.
    terms_file = ROOT / ".git" / "private-terms"
    terms = terms_file.read_text(encoding="utf-8").splitlines() if terms_file.is_file() else []
    private_patterns = [re.compile(r"\b" + re.escape(t.strip()) + r"\b", re.I) for t in terms if t.strip()]
    for path in workspace_files():
        if path.suffix.lower() in {".litertlm", ".safetensors", ".gguf", ".onnx", ".mrg", ".apks"}:
            issues.append("[private_input] keep private inputs outside source trees")
            continue
        if path.suffix.lower() in SKIP_EXTS:
            continue
        # Don't flag this compliance script itself or gitleaks regex definitions
        rel = path.relative_to(ROOT).as_posix()
        if path.name == "google-services.json":
            if rel != "apps/android/app/src/release/google-services.json":
                issues.append("[unexpected_google_configuration] use the ignored release file")
            continue
        if rel in {"tools/compliance/check_all.py", ".gitleaks.toml"}:
            continue

        try:
            text = path.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            continue

        if rel in {"apps/android/app/gradle.lockfile", "apps/android/app/reporting.lockfile",
                   "apps/android/app/delivery.lockfile", "apps/android/conversation/gradle.lockfile"}:
            libraries = {line.partition("=")[0] for line in text.splitlines() if line.startswith("com.google.firebase:")}
            permitted = FIREBASE if rel.endswith("reporting.lockfile") else {
                item for item in FIREBASE if ":firebase-encoders" in item
            }
            if libraries != permitted:
                issues.append("[unreviewed_firebase_components] review the release graph")
        if path.suffix in (".java", ".kt") and "/src/" in rel and "/androidTest/" not in rel:
            if "com.google.firebase" in text and rel != (
                "apps/android/app/src/reporting/java/gr/myrights/app/diagnostics/PlatformCrashConsent.kt"
            ):
                issues.append(f"[unexpected_firebase_client] in {rel}")
            if re.search(r"\b(setCrashlyticsCollectionEnabled|setDataCollectionDefaultEnabled|"
                         r"setUserId|setCustomKey[s]?|recordException|setCrashlyticsCollectionEnabledAsync)\s*\("
                         r"|\bsdk\s*\.\s*log\s*\(", text):
                issues.append(f"[unexpected_reporting_data] in {rel}")
        if any(pattern.search(text) for pattern in private_patterns):
            issues.append(f"[private_term] in {rel}")
        for pattern, tag in FORBIDDEN_TEXT_PATTERNS:
            # Allow mentioning forbidden SDKs in docs/markdown analysis ONLY when discussing prohibition
            if tag == "forbidden_cloud_or_telemetry_sdk" and rel.startswith("docs/"):
                continue
            if tag == "unexpected_internet_permission":
                if rel.endswith(".md") or rel.startswith("docs/"):
                    continue
                if rel == "apps/android/app/src/reporting/AndroidManifest.xml":
                    continue
                # Allow explicit tools:node="remove" lines that strip transitive INTERNET permissions
                offending = [ln for ln in text.splitlines() if pattern.search(ln) and 'tools:node="remove"' not in ln]
                if not offending:
                    continue
            if tag == "allow_backup_enabled" and rel.endswith(".md"):
                continue
            if tag == "hardcoded_keystore_password" and rel.endswith(".md"):
                continue
            if pattern.search(text):
                issues.append(f"[{tag}] in {rel}")

        for match in EMAIL_RE.finditer(text):
            domain = match.group(1).lower()
            if domain in ALLOWED_PUBLIC_DOMAINS or any(domain.endswith("." + d) for d in ALLOWED_PUBLIC_DOMAINS):
                continue
            if "example" in domain or "myrights" in domain:
                continue
            issues.append(f"[personal_or_unapproved_email] in {rel}")

    return issues


def check_license_policy() -> list[str]:
    issues: list[str] = []
    policy = json.loads(POLICY_PATH.read_text(encoding="utf-8"))
    allowed_reuse = set(policy["allowed_data_reuse_statuses"])
    blocked_reuse = set(policy["blocked_data_reuse_statuses"])

    sources = json.loads((ROOT / "data" / "sources" / "sources.json").read_text(encoding="utf-8"))
    for src in sources:
        rs = src.get("reuse_status")
        if rs in blocked_reuse or rs not in allowed_reuse:
            issues.append(f"[license_data_reuse] Source {src['id']} has disallowed reuse_status='{rs}'")

    # Track SDK grants separately from cost approval. Neither auto-approves distribution.
    if sorted(policy.get("permitted_fees", [])) != [
        "google_play_billing_purchase_commission", "owner_paid_google_play_registration_once"
    ]:
        issues.append("[fee_policy] Review all fees before changing distribution")
    expected = {entry["artifact"] + ":" + entry["version"] for entry in policy["explicit_platform_exceptions"]
                if entry["license"] == "Android-SDK-License-Agreement"}
    inventory = json.loads((POLICY_PATH.parent / "runtime-metadata.json").read_bytes())
    actual = {name for name, metadata in inventory.items()
              if metadata["declared"] == "LicenseRef-Android-SDK-License-Agreement"}
    if actual != expected:
        issues.append("[sdk_inventory] Review changed Android SDK terms and versions")
    notices = json.loads((POLICY_PATH.parent / "embedded-notices.json").read_bytes())
    preview = json.loads((POLICY_PATH.parent / "evaluation-metadata.json").read_bytes())
    delivery = {entry["artifact"] + ":" + entry["version"] for entry in policy["evaluation_only_play_sdks"]
                if entry["license"] == "LicenseRef-Play-Core-SDK" and entry["distribution_review"] == "pending"}
    if (delivery != {coord for coord in preview if coord.startswith("com.google.android.play:")}
            or len(delivery) != len(policy["evaluation_only_play_sdks"])
            or delivery & inventory.keys()):
        issues.append("[sdk_inventory] Review changed evaluation-only Play components")
    if (not (actual | delivery).issubset(notices) or not notices.keys() <= inventory.keys() | preview.keys()
            or any(notices[key]["archive_sha256"] != preview[key]["archive_sha256"] for key in notices.keys() & preview.keys())):
        issues.append("[sdk_notices] Missing or stale publisher attribution")
    for record in notices.values():
        if set(record) != {"archive_sha256", "notice_sha256"} or not all(
                re.fullmatch(r"[a-f0-9]{64}", digest) for digest in record.values()):
            issues.append("[sdk_notices] Invalid publisher evidence")
    if len(expected) != len(policy["explicit_platform_exceptions"]):
        issues.append("[sdk_inventory] Duplicate or unrecognised platform exception")
    for coord in inventory:
        if coord.startswith(("com.google.android.libraries.places:", "com.google.maps:", "com.google.maps.android:",
                             "com.google.android.gms:play-services-maps:")):
            issues.append("[fee_policy] Paid location service requires review")
    for path in (ROOT / "apps/android/app/src/main/java").rglob("*.kt"):
        if re.search(r"com\.google\.android\.(?:gms\.(?:location|maps)|libraries\.places)\.",
                     path.read_text(encoding="utf-8")):
            issues.append("[fee_policy] Unexpected location service use")
    for metadata in inventory.values():
        if metadata["declared"] not in {*policy["allowlist_spdx"], "LicenseRef-Android-SDK-License-Agreement"}:
            issues.append("[license] Unapproved runtime license")

    # Check Gradle dependency files do not contain copyleft or dynamic '+' versions
    for df in workspace_files():
        if not df.name.endswith(".gradle.kts") and df.name != "libs.versions.toml":
            continue
        text = df.read_text(encoding="utf-8")
        rel = df.relative_to(ROOT).as_posix()
        for line in text.splitlines():
            if "META-INF/" in line or line.strip().startswith("//"):
                continue
            for bad in ["org.gnu.", "gpl", "agpl", "lgpl", "itextpdf"]:
                if re.search(rf"(?i)\b{re.escape(bad)}", line):
                    issues.append(f"[license_denylist_dep] '{bad}' in {rel}")
        if re.search(r":\+\"|\d+\.\+\"", text):
            issues.append(f"[unpinned_dynamic_version] dynamic '+' version in {rel}")

    # Check no services/api directory exists (PDF B/17)
    if (ROOT / "services" / "api").exists():
        issues.append("[zero_infra_violation] services/api directory must not exist")

    return issues


def check_model_registry() -> list[str]:
    issues: list[str] = []
    reg = json.loads((ROOT / "data" / "model_registry.json").read_text(encoding="utf-8"))
    policy = json.loads(POLICY_PATH.read_text(encoding="utf-8"))
    denylist = policy["denylist_patterns"]

    for cand in reg.get("candidates", []):
        if cand["id"] == "deterministic_fallback":
            continue
        lic = cand.get("license", "UNKNOWN").upper()
        for bad in denylist:
            if bad.upper() in lic:
                issues.append(f"[model_license_denied] {cand['id']} license='{cand.get('license')}'")
        if cand.get("approved") and not cand.get("benchmark_report"):
            issues.append(f"[model_unbenchmarked] {cand['id']} cannot be approved without benchmark_report")
    return issues


def check_languages() -> list[str]:
    """Catch missing shipped copy and changed data. Wording still needs editorial review."""
    from xml.etree import ElementTree

    main = ROOT / "apps/android/app/src/main"
    assets = main / "assets"
    languages = ("sq", "ro", "bg", "sr", "tr")
    issues: list[str] = []
    required: set[str] = set()

    def collect(value):
        if isinstance(value, dict):
            for field, part in value.items():
                if field.endswith("_en") and part:
                    for line in part.splitlines() if isinstance(part, str) else part:
                        if line.strip() and not re.fullmatch(r"\{\{\w+}}", line):
                            required.add(line)
                collect(part)
        elif isinstance(value, list):
            for part in value:
                collect(part)

    catalog = json.loads((assets / "catalog.json").read_text(encoding="utf-8"))
    collect(catalog)
    for path in (main / "java").rglob("*.kt"):
        for literal in re.findall(r'\btr\(("(?:[^"\\]|\\.)*")', path.read_text(encoding="utf-8")):
            required.add(json.loads(literal))

    mixed_word = re.compile(r"[A-Za-z][\u0400-\u04ff]|[\u0400-\u04ff][A-Za-z]")

    def android_copy(path):
        result = {}
        if path.exists():
            for node in ElementTree.parse(path).findall("string"):
                key = node.attrib["name"]
                value = "".join(node.itertext()).strip()
                if not value or key in result:
                    issues.append(f"{path.parent.name}/{path.name}: empty or duplicate string {key}")
                if mixed_word.search(re.sub(r"\\[nrt]", " ", value)):
                    issues.append(f"{path.parent.name}/{path.name}: mixed Latin and Cyrillic letters in {key}")
                result[key] = value
        return result

    def markers(value):
        placeholders = re.findall(r"%(?:\d+\$)?[sdf]|(?<!\w)\d+(?!\w)", value)
        services = set(re.findall(r"\b(?:Google Play|Crashlytics|Firebase)\b", value))
        return sorted(placeholders), services

    for base in (main / "res/values").glob("*.xml"):
        names = android_copy(base)
        if not names:
            continue
        for lang in ("el", "en", *languages):
            resource = main / "res" / ("values-" + lang) / base.name
            found = android_copy(resource)
            for key in found.keys() & names.keys():
                if markers(names[key]) != markers(found[key]):
                    issues.append(f"{lang}/{base.name}: verify placeholders, service names or numbers in {key}")
            if found.keys() != names.keys():
                issues.append(f"{lang}/{base.name}: mismatched Android string resources")

    # Preserve the names people need to recognise on official forms and sites.
    identifiers = re.compile(
        r"(?<![\w.])(?:[\w-]+\.)+gr\b|\b(?:EETT|AADE|EFET|TAXISnet|HCAA|RAAEY|HOBIS|MyRAE|MyRAAEY|"
        r"MyCoast|MyStreet|e-EFKA|SOLVIT|HEDNO|EYDAP|EYATH|TDE|DEYA|Google Play|ADAE|ESY|"
        r"DED|ECC|HLI|EOF|NTA)\b"
    )

    def tokens(value):
        return sorted(re.findall(r"\{\{\w+}}|\{\d+}|\d+|[{}]", value) + identifiers.findall(value))

    def unique(pairs):
        if len(pairs) != len(dict(pairs)):
            raise ValueError("Duplicate translation key")
        return dict(pairs)

    copies = {lang: json.loads((assets / "languages" / f"{lang}.json").read_text(encoding="utf-8"),
                               object_pairs_hook=unique) for lang in languages}
    # Numbers and proper names can survive a reversal of meaning. Recheck these
    # specific instructions against the source before changing any translation.
    critical_clauses = {
        (("proc_emergency_112",), "exclusions"): (
            "Το 112 είναι μόνο για έκτακτες ανάγκες.", "Use 112 for emergencies only.",
            "Telefononi 112 vetëm në raste urgjente.", "Sunați la 112 doar în caz de urgență.",
            "Звънете на 112 само при спешни случаи.", "Позовите 112 само у хитним случајевима.",
            "112’yi yalnızca acil durumlarda arayın.",
        ),
        (("proc_hli_named_dispute",), "exclusions"): (
            "Η διαδικασία στην Επιθεώρηση δεν υποκαθιστά την αγωγή. Οι δικαστικές προθεσμίες για την απόλυση",
            "This process doesn’t replace a court claim. Deadlines for dismissal",
            "nuk zëvendëson padinë në gjykatë. Afatet për të kundërshtuar largimin nga puna",
            "nu ține locul unei acțiuni în instanță. Termenele pentru contestarea concedierii",
            "не замества съдебния иск. Сроковете за оспорване на уволнение",
            "не замењује тужбу. Рокови за оспоравање отказа",
            "dava açmanın yerini tutmaz. İşten çıkarılmaya itiraz etmek",
        ),
        (("proc_debt_third",), "summary"): (
            "Μην καταχωρίσετε προσωπικά του στοιχεία.", "Leave out their personal details.",
            "Mos përfshini të dhënat personale të atij personi.", "Nu includeți datele personale ale destinatarului.",
            "Не включвайте личните данни на получателя.", "Не наводите личне податке те особе.",
            "Bilgileri alan kişinin kişisel bilgilerini yazmayın.",
        ),
        (("proc_health_complaint", "proc_health_access", "proc_health_guidance"), "exclusions"): (
            "Μη γράφετε ιατρικά στοιχεία στην εφαρμογή.", "Keep medical details out of the app.",
            "Mos shkruani të dhëna mjekësore në aplikacion.", "Nu introduceți date medicale în aplicație.",
            "Не въвеждайте медицински данни в приложението.", "Не уносите медицинске податке у апликацију.",
            "Uygulamaya sağlık bilgilerinizi yazmayın.",
        ),
    }
    procedures = {p["id"]: p for p in catalog["procedures"]}
    locales = ("el", "en", *languages)
    # GuideExcerpt renders the instructions, notices and references on one
    # expanded card. Check the translated text, including source descriptions.
    guide_sources = {source["id"]: source for source in catalog["sources"]}
    for proc in procedures.values():
        steps = (proc.get("walkthrough") or {}).get("items", [])
        if not steps:
            continue
        for lang in locales:
            suffix = "_el" if lang == "el" else "_en"
            lines = [proc["title" + suffix], proc["summary" + suffix]]
            lines.extend(step["text" + suffix] for step in steps)
            visible = []
            for name in ("warnings", "exclusions", "evidence_checklist"):
                visible.extend(proc.get(name + suffix, []))
            for source_id in proc["source_ids"]:
                source = guide_sources.get(source_id, {})
                visible.extend((source.get("title" + suffix),
                                source.get("legal_reference" if lang == "el" else "legal_reference_en")))
            # GuideAdvice intentionally reuses a step as the timing note and
            # hides the second copy. Repeated statutory notices across sources
            # are valid, but they must not duplicate a step or its summary.
            seen = set()
            for line in visible:
                rendered = copies[lang].get(line, "") if lang in copies else line
                if isinstance(rendered, str) and rendered.strip():
                    seen.add(" ".join(rendered.casefold().split()))
            for line in lines:
                rendered = copies[lang].get(line, "") if lang in copies else line
                if not isinstance(rendered, str) or not rendered.strip():
                    continue  # Missing translations are checked separately.
                key = " ".join(rendered.casefold().split())
                if key in seen:
                    issues.append(f"{lang}/{proc['id']}: repeated text in guide")
                    break
                seen.add(key)
    insurance_labels = tuple(
        android_copy(main / "res" / f"values-{lang}" / "navigation.xml").get("topic_insurance")
        for lang in locales
    )
    critical_clauses[(("proc_bank_complaint_step1",), "exclusions")] = insurance_labels
    for (targets, field), clauses in critical_clauses.items():
        for target in targets:
            if target not in procedures:
                issues.append(f"{target}: missing guide with a required instruction")
                continue
            p = procedures[target]
            for lang, phrase in zip(locales, clauses, strict=True):
                value = p[field + ("_el" if lang == "el" else "_en")]
                values = [value] if isinstance(value, str) else value
                rendered = [copies[lang].get(v, "") if lang in copies else v for v in values]
                if not phrase or not any(phrase in v for v in rendered if isinstance(v, str)):
                    issues.append(f"{lang}/{target}: check the required {field} wording or menu label")
    required.update(key for table in copies.values() for key in table)
    for lang, table in copies.items():
        for key in sorted(required):
            text = table.get(key, "")
            if not isinstance(text, str) or not text.strip():
                issues.append(f"{lang}: missing translation for {key[:60]!r}")
            elif mixed_word.search(text):
                issues.append(f"{lang}: mixed Latin and Cyrillic letters for {key[:60]!r}")
            elif tokens(key) != tokens(text):
                issues.append(f"{lang}: changed references, placeholders or numbers for {key[:60]!r}")
            elif re.search(r"@|://|[\x00-\x08\u202a-\u202e]|&\w+;|\b(\w+)(?:\s+\1){2}\b", text, re.I):
                issues.append(f"{lang}: unexpected content for {key[:60]!r}")
    return issues


def main() -> int:
    all_issues = []
    all_issues.extend(scan_leaks_and_zero_cost())
    all_issues.extend(check_license_policy())
    all_issues.extend(check_model_registry())
    all_issues.extend(check_languages())

    if all_issues:
        print("COMPLIANCE GATE FAILED:")
        for i in all_issues:
            print(f"  - {i}")
        return 1

    print("COMPLIANCE GATE PASSED: no matches in the configured source, dependency, language and model checks.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
