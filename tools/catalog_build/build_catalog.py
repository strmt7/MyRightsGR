#!/usr/bin/env python3
"""Local catalog builder, integrity validator, and Ed25519 manifest signer.

NOT a production server. Runs exclusively on developer workstations or CI.
"""
from __future__ import annotations

import argparse
import base64
import hashlib
import json
import re
import sys
from collections import defaultdict, deque
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any
from urllib.parse import urlsplit

if __package__:
    from .review_policy import LANGUAGES, athens_day, release_input, review_digest
    from .verify_signature import verify_packaged
else:
    from review_policy import LANGUAGES, athens_day, release_input, review_digest
    from verify_signature import verify_packaged

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools/ingest"))
try:
    from check_sources import valid_insertion
finally:
    sys.path.pop(0)

# First build with coach follow-ups for service type, ticket, timing and complaints.
# Raise this when an older app could not present a new catalogue correctly.
MIN_APP_VERSION = 7
DATA_DIR = ROOT / "data"
ANDROID_ASSETS = ROOT / "apps" / "android" / "app" / "src" / "main" / "assets"
SCHEMA_PATH = DATA_DIR / "schemas" / "catalog.schema.json"
MANIFEST_SCHEMA_PATH = DATA_DIR / "schemas" / "manifest.schema.json"


def load_json(path: Path) -> Any:
    return json.loads(path.read_text(encoding="utf-8"))


def write_canonical_json(path: Path, data: Any) -> bytes:
    path.parent.mkdir(parents=True, exist_ok=True)
    payload = (json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    path.write_bytes(payload)
    return payload


def detect_requires_cycles(edges: list[dict[str, Any]]) -> list[str]:
    adj: dict[str, list[str]] = defaultdict(list)
    indeg: dict[str, int] = defaultdict(int)
    nodes: set[str] = set()

    for edge in edges:
        if edge.get("relation") != "requires":
            continue
        u = edge["from"]
        v = edge["to"]
        adj[u].append(v)
        indeg[v] += 1
        nodes.add(u)
        nodes.add(v)

    queue = deque(n for n in nodes if indeg[n] == 0)
    visited = 0
    while queue:
        n = queue.popleft()
        visited += 1
        for nxt in adj[n]:
            indeg[nxt] -= 1
            if indeg[nxt] == 0:
                queue.append(nxt)

    if visited != len(nodes):
        return sorted(n for n in nodes if indeg[n] > 0)
    return []


# Fields supplied to draftFromTemplate by the case editor.
DRAFT_FIELDS = frozenset({
    "sender_name", "sender_contact", "recipient_name", "order_ref",
    "order_number", "purchase_ref", "complaint_ref", "line_number",
    "policy_number", "postal_address", "contact_email",
    "tracking_number", "supply_number", "bank_ref", "booking_ref",
    "flight_number", "case_number", "correspondence_ref", "request_details",
    "event_date", "desired_remedy", "summary", "today",
})
DRAFT_TOKEN = re.compile(r"\{\{([a-zA-Z0-9_]+)}}")


def validate_draft_pair(template: dict[str, Any]) -> list[str]:
    """The two drafts may order or repeat the same facts differently.

    >>> pair = dict(id="sample", title_el="Αίτημα", title_en="Request",
    ...             body_el="{{summary}} {{today}}", body_en="{{today}} {{summary}} {{summary}}")
    >>> validate_draft_pair(pair)
    []
    >>> all(validate_draft_pair(dict(pair, body_en=body)) for body in
    ...     ["", "{{summary}}", "{{unknown}}", "{{summary}} {{today}} {extra}"])
    True
    >>> bool(validate_draft_pair(dict(pair, body_el="{{extra}}", body_en="{{extra}}")))
    True
    """
    errors = []
    fields = {}
    for language in ("el", "en"):
        label = f"Template {template['id']} ({language})"
        title, body = template.get(f"title_{language}"), template.get(f"body_{language}")
        if not isinstance(title, str) or not title.strip():
            errors.append(f"{label} needs a title")
        if not isinstance(body, str) or not body.strip():
            errors.append(f"{label} needs a body")
            continue
        fields[language] = set(DRAFT_TOKEN.findall(body))
        if not fields[language].issuperset(template.get("required_facts", [])):
            errors.append(f"{label} omits a required field")
        if fields[language] - DRAFT_FIELDS:
            errors.append(f"{label} has unsupported draft fields")
        if re.search(r"[{}]", DRAFT_TOKEN.sub("", body)):
            errors.append(f"{label} has malformed placeholders")
    if len(fields) == 2 and fields["el"] != fields["en"]:
        errors.append(f"Template {template['id']} uses different fields in Greek and English")
    return errors


def web_host(url: str) -> str:
    try:
        parts = urlsplit(url)
        if (parts.scheme != "https" or parts.username is not None or parts.port not in (443, None)
                or re.search(r"[\s\\]", url) or any(x in url.lower() for x in
                    ("login.gsis.gr", "taxisnet", "oauth/authorize", "captcha"))):
            return ""
        return parts.hostname or ""
    except ValueError:
        return ""


def primary_url(auth: dict[str, Any], url: str) -> bool:
    host = web_host(url)
    domain = auth["official_domain"].lower()
    return bool(domain and host and (host == domain or host.endswith("." + domain)))


def valid_explanations(proc: dict[str, Any]) -> bool:
    """Never infer ineligibility from an optional question or a missing fact."""
    notes = proc.get("explanations", [])
    advice = proc.get("advice", [])
    if not notes and not advice:
        return True
    predicates = proc.get("predicates", [])
    if not isinstance(predicates, list) or not all(isinstance(p, dict) for p in predicates):
        return False
    by_key = defaultdict(list)
    for predicate in predicates:
        if not isinstance(predicate.get("fact_key"), str):
            return False
        by_key[predicate["fact_key"]].append(predicate)
    if len(by_key["sector"]) != 1:
        return False
    def choices(name: str) -> set[str]:
        conditions = by_key.get(name, [])
        if len(conditions) != 1 or conditions[0].get("critical", True) is not True:
            return set()
        cond = conditions[0]
        op, value = cond.get("op"), cond.get("value")
        if op == "equals":
            options = [value]
        elif op == "in" and isinstance(value, list):
            options = value
        else:
            return set()
        result = set()
        for option in options:
            if isinstance(option, bool):
                option = str(option).lower()
            if not isinstance(option, str) or not re.fullmatch("[a-z][a-z0-9_]{0,63}", option):
                return set()
            result.add(option)
        return result

    seen = set()
    prompts = {}
    parents = {}
    for index, note in enumerate(notes + advice):
        key, answer = note["fact_key"], note["answer"]
        pair = (key, answer)
        if key == "sector" or pair in seen or key in note["requires"] or not set(note["source_ids"]) <= set(proc.get("source_ids", [])):
            return False
        seen.add(pair)
        for name in note["requires"]:
            if name == "sector" or len(by_key[name]) != 1 or by_key[name][0].get("critical", True) is not True:
                return False
        if index < len(notes):
            valid = choices(key)
            if "given" in note or not valid or answer in valid:
                return False
        else:
            given = note.get("given", {})
            if not given or key in by_key or key in {"is_emergency", "event_date", "region"}:
                return False
            prompt = (given, note["requires"])
            if key in prompts and prompts[key] != prompt:
                return False
            for name, value in given.items():
                if name in {key, "sector", *note["requires"]}:
                    return False
                if name in by_key:
                    if value not in choices(name):
                        return False
                else:
                    parent = parents.get((name, value))
                    if (not parent or not parent["given"].items() <= given.items()
                            or not set(parent["requires"]) <= set(note["requires"])):
                        return False
            parents[pair] = note
            prompts[key] = prompt
        for lang in ("el", "en"):
            lines = (note["headline_" + lang], note["reason_" + lang], note["next_" + lang])
            if len(lines[0].encode("utf-16-le")) > 320 or len(set(lines)) != len(lines) or any(
                not line.strip() or line.strip() != line or "://" in line or len(line.encode("utf-16-le")) > 1280
                or re.search(r"[\x00-\x1f\x7f-\x9f]", line) for line in lines
            ):
                return False
    return True


def valid_provisions(source: dict) -> bool:
    if "provisions" not in source:
        return True
    notes = source["provisions"]
    if (source.get("reuse_status") != "public_domain_statute_reference"
            or source.get("media_type", "application/pdf") != "application/pdf"
            or not re.fullmatch("sha256:[0-9a-f]{64}", str(source.get("content_hash")))
            or not isinstance(notes, list) or not 1 <= len(notes) <= 64):
        return False
    seen = set()
    for note in notes:
        if (not isinstance(note, dict) or set(note) - {"read_with", "introduced_by"} != {
                "article", "page", "text_el", "text_en", "guide_ids"}
                or type(note["page"]) is not int or not 1 <= note["page"] <= 99999
                or not isinstance(note["article"], str)
                or not re.fullmatch("[1-9][0-9]{0,3}(?:[Α-ΡΣ-Ω]{1,3}|[A-Z]{1,3})?", note["article"])
                or note["article"] in seen):
            return False
        for ids, minimum, maximum in ((note["guide_ids"], 1, 12), (note.get("read_with", []), 0, 4)):
            if (not isinstance(ids, list) or not minimum <= len(ids) <= maximum
                    or any(not isinstance(key, str) or not key.strip() for key in ids)
                    or len(ids) != len(set(ids))):
                return False
        for line in (note["text_el"], note["text_en"]):
            if not isinstance(line, str) or not 1 <= len(line) <= 960 or line != line.strip():
                return False
        seen.add(note["article"])
    return True


def validate_catalog(catalog: dict[str, Any]) -> list[str]:
    errors: list[str] = []

    try:
        import jsonschema  # type: ignore

        schema = load_json(SCHEMA_PATH)
        jsonschema.validate(instance=catalog, schema=schema)
    except ImportError:
        errors.append("Missing dependency: jsonschema")
    except Exception as exc:
        return [f"Catalog schema error: {exc}"]

    source_ids = {s["id"] for s in catalog["sources"]}
    registry = {a["id"]: a for a in catalog["authorities"]}
    procedure_ids = {p["id"] for p in catalog["procedures"]}
    template_ids = {t["id"] for t in catalog["templates"]}

    statute_ids = {s["id"] for s in catalog["sources"]
                   if s.get("reuse_status") == "public_domain_statute_reference"}
    reviewed_ids = {s["id"] for s in catalog["sources"] if s.get("review_status") == "reviewed"}

    # Duplicate checks
    for label, items in [
        ("source", catalog["sources"]),
        ("authority", catalog["authorities"]),
        ("procedure", catalog["procedures"]),
        ("template", catalog["templates"]),
    ]:
        seen: set[str] = set()
        for item in items:
            iid = item["id"]
            if iid in seen:
                errors.append(f"Duplicate {label} id: {iid}")
            seen.add(iid)

    # Cross-reference checks
    cited_groups = {p["id"]: set(p.get("source_ids", [])) for p in catalog["procedures"]}
    pinned = {s["id"] for s in catalog["sources"] if s["id"] in statute_ids
              and re.fullmatch("sha256:[0-9a-f]{64}", str(s.get("content_hash")))}
    records = {s["id"]: s for s in catalog["sources"]}
    editions: set[tuple[str, str]] = set()
    for src in catalog["sources"]:
        if not valid_provisions(src):
            errors.append(f"Source {src['id']} has invalid article notes")
        else:
            for note in src.get("provisions", []):
                key = (src["content_hash"], note["article"])
                others = set(note.get("read_with", []))
                if (key in editions or src["id"] in others or not others <= pinned
                        or not valid_insertion(src, note, records)
                        or not all({src["id"]} | others <= cited_groups.get(guide, set())
                                   for guide in note["guide_ids"])):
                    errors.append(f"Source {src['id']} has duplicate or unrelated article notes")
                editions.add(key)
        if not all(str(src.get(field) or "").strip() for field in ("title_el", "title_en", "legal_reference", "legal_reference_en")):
            errors.append(f"Missing Greek or English reference text in {src['id']}")
        url = src.get("url", "")
        if not url.startswith("https://"):
            errors.append(f"Source {src['id']} URL must use HTTPS: {url}")
        if src.get("reuse_status") == "cc_by_sa_verbatim":
            errors.append(f"Source {src['id']} has blocked reuse_status=cc_by_sa_verbatim")

    for auth in catalog["authorities"]:
        if not auth["official_url"].startswith("https://"):
            errors.append(f"Authority {auth['id']} official_url must use HTTPS")
        domain = auth["official_domain"]
        for address in auth.get("service_urls", []):
            if not web_host(address) or not any(
                p["authority_id"] == auth["id"] and p["channel"].get("official_url") == address
                and p["channel"].get("channel_type") in {"web_handoff", "manual_fallback"}
                for p in catalog["procedures"]
            ):
                errors.append(f"Authority {auth['id']} needs a matching service channel")
        if not primary_url(auth, auth["official_url"]):
            errors.append(
                f"Authority {auth['id']} domain '{domain}' not found in official_url '{auth['official_url']}'"
            )

    templates = {t["id"]: t for t in catalog["templates"]}
    routing_keys = {p["fact_key"] for proc in catalog["procedures"] for p in proc.get("predicates", [])}
    for proc in catalog["procedures"]:
        pid = proc["id"]
        if proc["authority_id"] not in registry:
            errors.append(f"Procedure {pid} references unknown authority_id: {proc['authority_id']}")
        if not proc.get("source_ids"):
            errors.append(f"Procedure {pid} must cite at least one source_id")
        for sid in proc.get("source_ids", []):
            if sid not in source_ids:
                errors.append(f"Procedure {pid} references unknown source_id: {sid}")
        cited = set(proc.get("source_ids", []))
        if proc.get("reading_source_id") not in cited:
            errors.append(f"Procedure {pid} needs a cited reading link")
        if any(note["fact_key"] in routing_keys for note in proc.get("advice", [])):
            errors.append(f"Procedure {pid} uses a routing fact for optional advice")
        if not valid_explanations(proc):
            errors.append(f"Procedure {pid} needs a distinct, cited explanation for each failed condition")
        walk = proc.get("walkthrough")
        if walk:
            entries = walk["items"]
            links = [row["link_id"] for row in entries if "link_id" in row and "link_article" not in row]
            pages: set[tuple[str, int]] = set()
            if proc.get("reading_source_id") not in links or len(set(links)) != len(links):
                errors.append(f"Procedure {pid} walkthrough needs the reading link and no duplicate links")
            for row in entries:
                if not set(row["source_ids"]) <= cited or ("link_id" in row and row["link_id"] not in row["source_ids"]):
                    errors.append(f"Procedure {pid} needs a cited source for each step and its link")
                if "link_article" in row:
                    source = records.get(row.get("link_id"), {})
                    notes = [n for n in source.get("provisions", []) if isinstance(n, dict)
                             and n.get("article") == row["link_article"] and pid in n.get("guide_ids", [])]
                    if len(notes) != 1 or not valid_provisions(source):
                        errors.append(f"Procedure {pid} needs a matching article in the cited edition")
                        continue
                    target = (source["content_hash"], notes[0]["page"])
                    if target in pages:
                        errors.append(f"Procedure {pid} repeats the same article page")
                    pages.add(target)
            for lang in ("el", "en"):
                lines = [row[f"text_{lang}"] for row in entries]
                if len(set(lines)) != len(lines) or any(
                    not line.strip() or line.strip() != line or "://" in line or len(line.encode("utf-16-le")) > 1280
                    or re.search(r"[\x00-\x1f\x7f-\x9f]", line) for line in lines
                ):
                    errors.append(f"Procedure {pid} needs distinct plain text instructions in {lang}")
        if not cited.intersection(statute_ids):
            errors.append(f"Procedure {pid} needs a direct legal reference")
        for lang in ("el", "en"):
            step = (proc.get(f"next_step_{lang}") or "").strip()
            if not step or step == (proc.get(f"summary_{lang}") or "").strip():
                errors.append(f"Procedure {pid} needs a distinct next step in {lang}")
            checklist = proc.get(f"evidence_checklist_{lang}") or []
            if not checklist or not all(item.strip() for item in checklist):
                errors.append(f"Procedure {pid} needs a non-empty checklist in {lang}")
        tid = proc.get("template_id")
        if tid in templates and not set(templates[tid]["source_ids"]) <= cited:
            errors.append(f"Procedure {pid} does not cite its template sources")
        if (proc.get("remedy_type") == "formal_appeal" and not tid
                and proc["channel"]["channel_type"] != "information_only"):
            errors.append(f"Procedure {pid} has no dedicated appeal form")
        if tid is not None and tid not in template_ids:
            errors.append(f"Procedure {pid} references unknown template_id: {tid}")
        dr = proc.get("deadline_rule")
        if dr:
            if not dr.get("source_ids") or not set(dr["source_ids"]) <= cited:
                errors.append(f"Procedure {pid} must cite the time limit sources")
            if not all((dr.get(f"note_{lang}") or "").strip() for lang in ("el", "en")):
                errors.append(f"Procedure {pid} missing timing explanation")
            for sid in dr.get("source_ids", []):
                if sid not in source_ids:
                    errors.append(f"Procedure {pid} deadline references unknown source_id: {sid}")
            if dr.get("unit") not in {"calendar_days", "calendar_months", "calendar_years"}:
                errors.append(f"Procedure {pid} needs a recognised calendar unit")
            if dr.get("is_verified"):
                if not (type(dr.get("amount")) is int and dr["amount"] > 0 and dr.get("unit") == "calendar_days"):
                    errors.append(f"Procedure {pid} needs a supported positive calendar interval")
                if (proc.get("review_status") != "reviewed" or not dr.get("source_ids")
                        or not set(proc["source_ids"] + dr["source_ids"]).issubset(reviewed_ids)):
                    errors.append(f"Procedure {pid} cannot mark a deadline verified without reviewed sources and procedure")
        if len(proc.get("evidence_checklist_el", [])) != len(proc.get("evidence_checklist_en", [])):
            errors.append(f"Procedure {pid} needs matching checklist rows in both languages")
        ch = proc.get("channel", {})
        authority = registry.get(proc["authority_id"])
        target = ch.get("official_url", "")
        if authority and ch.get("channel_type") in {"web_handoff", "manual_fallback"} and not primary_url(authority, target):
            services = authority.get("service_urls", [])
            linked = {item.get("link_id") for item in (walk or {}).get("items", []) if "link_article" not in item}
            if target not in services or not any(
                s["id"] in linked and s["url"] == target for s in catalog["sources"]
            ):
                errors.append(f"Procedure {pid} needs the exact official service address and a link to it")
        if "summary_limit" in ch:
            limit = ch["summary_limit"]
            links = {item.get("link_id") for item in (walk or {}).get("items", []) if "link_article" not in item}
            if (type(limit) is not int or not 1 <= limit <= 100_000 or ch.get("channel_type") != "web_handoff"
                    or not any(s["id"] in links and s["url"] == ch.get("official_url") for s in catalog["sources"])):
                errors.append(f"Procedure {pid} needs a valid summary limit bound to its official web form")
        if ch.get("auto_submit_supported"):
            errors.append(f"Procedure {pid} sets auto_submit_supported=true (blocked without verified API approval)")
        if not ch.get("official_url", "").startswith("https://"):
            errors.append(f"Procedure {pid} channel official_url must use HTTPS")

    for edge in catalog["edges"]:
        if edge.get("initial_contact") and edge["relation"] != "escalates_to":
            errors.append("Initial contact must be connected to an escalation")
        if edge["from"] not in procedure_ids:
            errors.append(f"Edge references unknown 'from' procedure: {edge['from']}")
        if edge["to"] not in procedure_ids:
            errors.append(f"Edge references unknown 'to' procedure: {edge['to']}")
        if edge["relation"] not in {"requires", "alternative_to", "escalates_to", "supersedes", "conflicts_with"}:
            errors.append(f"Edge has invalid relation: {edge['relation']}")

    cycles = detect_requires_cycles(catalog["edges"])
    if cycles:
        errors.append(f"Cycle detected in 'requires' edges: {cycles}")

    for tpl in catalog["templates"]:
        errors.extend(validate_draft_pair(tpl))
        for sid in tpl.get("source_ids", []):
            if sid not in source_ids:
                errors.append(f"Template {tpl['id']} references unknown source_id: {sid}")

    return errors


def assemble_catalog(version: str) -> dict[str, Any]:
    now = datetime.strptime(version.rsplit(".", 1)[0], "%Y.%m.%d").replace(tzinfo=timezone.utc)
    expires = now + timedelta(days=90)
    return {
        "schema_version": "1.0.0",
        "catalog_version": version,
        "created_at": now.isoformat().replace("+00:00", "Z"),
        "expires_at": expires.isoformat().replace("+00:00", "Z"),
        "status": "draft",
        "sources": load_json(DATA_DIR / "sources" / "sources.json"),
        "authorities": load_json(DATA_DIR / "authorities" / "authorities.json"),
        "procedures": load_json(DATA_DIR / "procedures" / "procedures.json"),
        "edges": load_json(DATA_DIR / "procedures" / "edges.json"),
        "templates": load_json(DATA_DIR / "templates" / "templates.json"),
    }


def make_manifest(
    catalog: dict[str, Any],
    catalog_bytes: bytes,
    private_key_path: Path | None,
    key_id: str,
) -> dict[str, Any]:
    digest = hashlib.sha256(catalog_bytes).hexdigest()
    sig_b64 = "UNSIGNED_DRAFT_BUILD"
    if private_key_path is not None:
        from cryptography.hazmat.primitives import serialization
        from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey

        priv = serialization.load_pem_private_key(private_key_path.read_bytes(), password=None)
        if not isinstance(priv, Ed25519PrivateKey):
            raise ValueError("Signing key must be Ed25519")
        import re
        if key_id == "unsigned-draft" or not re.fullmatch(r"[a-zA-Z0-9_.-]{1,80}", key_id):
            raise ValueError("Provide a distinct signing key ID")
        signing_input = (
            f"{catalog['schema_version']}|{catalog['catalog_version']}|{digest}|{len(catalog_bytes)}|{MIN_APP_VERSION}|{key_id}"
        ).encode("utf-8")
        sig_b64 = base64.b64encode(priv.sign(signing_input)).decode("ascii")

    return {
        "schema_version": catalog["schema_version"],
        "catalog_version": catalog["catalog_version"],
        "created_at": catalog["created_at"],
        "expires_at": catalog["expires_at"],
        "min_app_version": MIN_APP_VERSION,
        "sha256": digest,
        "size": len(catalog_bytes),
        "signature": sig_b64,
        "key_id": key_id,
    }


def review_input(version: str | None) -> tuple[dict, str]:
    revision = load_json(DATA_DIR / "catalog_revision.json")
    draft = assemble_catalog(version or revision["catalog_version"])
    packs = {code: load_json(ANDROID_ASSETS / "languages" / f"{code}.json") for code in LANGUAGES}
    digest = review_digest(draft, packs)
    if revision["status"] == "draft":
        if set(revision) != {"catalog_version", "status"}:
            raise ValueError("A draft revision may only contain status and catalog_version")
        return draft, digest
    now = datetime.now(timezone.utc)
    return release_input(draft, revision, digest, athens_day(now), now), digest


def main() -> int:
    parser = argparse.ArgumentParser(description="Build & validate MyRightsGR catalog.")
    parser.add_argument("--version", help="Override the working version for a draft")
    parser.add_argument("--verify-only", action="store_true")
    parser.add_argument("--sign-key", type=Path, default=None, help="Offline Ed25519 PEM private key path")
    parser.add_argument("--key-id", default="unsigned-draft")
    parser.add_argument("--out-dir", type=Path, default=ANDROID_ASSETS)
    args = parser.parse_args()

    if args.verify_only and (args.sign_key or args.key_id != "unsigned-draft"):
        parser.error("Verification cannot sign or change the key ID")
    try:
        catalog, digest = review_input(args.version)
    except (ValueError, KeyError, TypeError, OSError) as exc:
        print(f"Invalid catalog review input: {exc}")
        return 1
    print(f"Catalog and translation review SHA-256: {digest}")
    reviewed = catalog["status"] == "reviewed"
    errors = validate_catalog(catalog)
    if errors:
        print("CATALOG VALIDATION FAILED:")
        for e in errors:
            print(f"  - {e}")
        return 1

    print(
        f"Catalog valid: {len(catalog['sources'])} sources, "
        f"{len(catalog['authorities'])} authorities, "
        f"{len(catalog['procedures'])} procedures, "
        f"{len(catalog['edges'])} edges, "
        f"{len(catalog['templates'])} templates."
    )

    if args.verify_only:
        expected = (json.dumps(catalog, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
        if (args.out_dir / "catalog.json").read_bytes() != expected:
            print("Bundled catalog differs from the validated source files")
            return 1
        manifest = load_json(args.out_dir / "catalog_manifest.json")
        if any(catalog[key] != manifest[key] for key in ("catalog_version", "schema_version", "created_at", "expires_at")):
            print("Manifest and catalog metadata differ")
            return 1
        if manifest["min_app_version"] != MIN_APP_VERSION:
            print("Manifest targets an incompatible application version")
            return 1
        if manifest["sha256"] != hashlib.sha256(expected).hexdigest() or manifest["size"] != len(expected):
            print("Manifest does not describe the bundled bytes")
            return 1
        import jsonschema
        jsonschema.validate(instance=manifest, schema=load_json(MANIFEST_SCHEMA_PATH))
        if reviewed:
            from cryptography.exceptions import InvalidSignature
            try:
                if not verify_packaged(args.out_dir):
                    return 1
            except (InvalidSignature, ValueError, OSError) as exc:
                print(f"Invalid reviewed package: {type(exc).__name__}")
                return 1
        return 0

    if reviewed and not args.sign_key:
        parser.error("Reviewed catalogs must be signed offline")
    if args.sign_key and args.sign_key.resolve().is_relative_to(ROOT):
        parser.error("Keep private signing keys outside the repository")
    if args.sign_key and args.out_dir.resolve().is_relative_to(ROOT):
        parser.error("Stage signed files outside the repository for separate verification")
    if args.sign_key and any((args.out_dir / file).exists()
                             for file in ("catalog.json", "catalog_manifest.json", "catalog_public.b64")):
        parser.error("Use a fresh staging directory for signed files")
    if not reviewed and (args.out_dir / "catalog_public.b64").exists():
        parser.error("Do not replace a provisioned package with a draft")
    catalog_bytes = (json.dumps(catalog, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    manifest = make_manifest(catalog, catalog_bytes, args.sign_key, args.key_id)

    try:
        import jsonschema  # type: ignore

        jsonschema.validate(instance=manifest, schema=load_json(MANIFEST_SCHEMA_PATH))
    except Exception as exc:
        print(f"Manifest schema error: {exc}")
        return 1

    # All checks, including key loading and signing, precede any file changes.
    args.out_dir.mkdir(parents=True, exist_ok=True)
    (args.out_dir / "catalog.json").write_bytes(catalog_bytes)
    write_canonical_json(args.out_dir / "catalog_manifest.json", manifest)
    print(f"Wrote {args.out_dir / 'catalog.json'} ({len(catalog_bytes)} bytes, sha256={manifest['sha256'][:16]}...)")
    print(f"Wrote {args.out_dir / 'catalog_manifest.json'} (key_id={manifest['key_id']})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
