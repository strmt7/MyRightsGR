"""Connect the legal reader, signed package and launch checks to one set of reviewed inputs."""
from datetime import date, datetime, timezone
from hashlib import sha256
import json
from pathlib import Path
import re
import subprocess
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

LANGUAGES = {"bg": "Български", "ro": "Română", "sq": "Shqip", "sr": "Српски", "tr": "Türkçe"}


def athens_day(now: datetime) -> date:
    try:
        return now.astimezone(ZoneInfo("Europe/Athens")).date()
    except ZoneInfoNotFoundError:
        # Windows Python often has no IANA data. Use the same JDK as the release check.
        tool = Path(__file__).resolve().parents[1] / "compliance/CheckUpload.java"
        value = subprocess.check_output(["java", "-Xmx128m", str(tool),
                                         now.astimezone(timezone.utc).isoformat()], text=True)
        return date.fromisoformat(value.strip())


def english_fields(item: dict) -> list[str]:
    fields = []
    for field, value in item.items():
        if field.endswith("_en"):
            fields.extend(value if isinstance(value, list) else [value])
    if item.get("deadline_rule"):
        fields.append(item["deadline_rule"]["note_en"])
    for note in item.get("explanations", []) + item.get("advice", []):
        fields.extend((note["headline_en"], note["reason_en"], note["next_en"]))
    for step in (item.get("walkthrough") or {}).get("items", []):
        fields.append(step["text_en"])
    fields.extend(note["text_en"] for note in item.get("provisions", []))
    return fields


def needs_translation(line: str) -> bool:
    return bool(line.strip() and not re.fullmatch(r"\{\{\w+}}", line))


def review_digest(catalog: dict, packs: dict[str, dict[str, str]]) -> str:
    """Bind the whole catalog and each localized line displayed in the legal reader.

    The final publication state is the only field applied after review. Cover the
    individual review flags, time limits, channel, graph, version and validity.
    Changes to unrelated screen labels do not change this review.
    """
    if set(packs) != set(LANGUAGES):
        raise ValueError("Missing or unexpected catalog language")
    keys = sorted({line for group in ("sources", "procedures", "authorities", "templates", "edges")
                   for item in catalog[group] for text in english_fields(item)
                   for line in text.split("\n") if needs_translation(line)})
    translations = {}
    for locale, pack in packs.items():
        if any(not isinstance(pack.get(key), str) or not pack[key].strip() for key in keys):
            raise ValueError(f"Incomplete catalog translations for {locale}")
        translations[locale] = {key: pack[key] for key in keys}
    payload = {"catalog": catalog | {"status": "draft"}, "translations": translations}
    raw = json.dumps(payload, sort_keys=True, ensure_ascii=False, allow_nan=False, separators=(",", ":"))
    return sha256(raw.encode("utf-8")).hexdigest()


def release_input(draft: dict, revision: dict, digest: str, today: date, now: datetime) -> dict:
    """Require the publisher's record. Never infer approval from a signature or set record flags."""
    if set(revision) != {"catalog_version", "status", "review_sha256"}:
        raise ValueError("Expected only the version, status and approved review digest")
    if revision["catalog_version"] != draft["catalog_version"] or draft["status"] != "draft":
        raise ValueError("Review and catalog versions or initial state differ")
    if revision["status"] != "reviewed" or revision["review_sha256"] != digest:
        raise ValueError("The reviewed catalog or its translations differ from the approved input")
    catalog = draft | {"status": revision["status"]}
    issues = review_gaps(catalog, today, now)
    if issues:
        raise ValueError("\n".join(issues))
    return catalog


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
