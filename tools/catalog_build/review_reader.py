"""Create a self-contained reader from the committed catalog and the five language packs."""
import argparse
from hashlib import sha256
from html import escape
import json
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[2]
if __package__:
    from .review_policy import LANGUAGES, english_fields, needs_translation, review_digest
else:
    from review_policy import LANGUAGES, english_fields, needs_translation, review_digest
GROUPS = {"procedures": "Διαδικασίες", "sources": "Πηγές", "authorities": "Φορείς",
          "templates": "Υποδείγματα", "edges": "Συνδέσεις"}
STYLE = """
*{box-sizing:border-box}body{margin:auto;max-width:66rem;color:#153b39;background:#eef5f3;
font:1rem/1.58 system-ui;padding:1rem;overflow-wrap:anywhere}h1,h2,h3{line-height:1.2}
article,header{background:white;border-radius:1.4rem;margin:1rem 0;padding:clamp(1rem,3vw,2.1rem)}
nav{display:flex;flex-wrap:wrap;gap:.8rem}a,summary{color:#006558;font-weight:600}
summary{cursor:pointer;padding:.5rem 0}article:target{outline:3px solid #098572}
pre{font:inherit;white-space:pre-wrap;background:#f2f7f6;border-radius:.6rem;padding:.8rem}
small{display:block;color:#4b6563}aside{background:#fff1d9;padding:1rem;border-radius:.8rem}
@media print{body{background:white}article{break-before:page}nav{display:none}}
"""


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT)


def read(revision, filename):
    return git("show", f"{revision}:apps/android/app/src/main/assets/{filename}")


def title(item):
    return item.get("title_el") or item.get("name_el") or item.get("id", "")


def panel(label, body):
    return f"<details><summary>{escape(label)}</summary>{body}</details>"


def render(revision):
    raw = read(revision, "catalog.json")
    catalog = json.loads(raw)
    manifest = json.loads(read(revision, "catalog_manifest.json"))
    digest = sha256(raw).hexdigest()
    if digest != manifest["sha256"] or manifest["size"] != len(raw):
        raise ValueError("Catalog mismatch")
    packs = {code: json.loads(read(revision, f"languages/{code}.json")) for code in LANGUAGES}
    sections = {group: catalog[group] for group in GROUPS}
    items = {r["id"]: r for group, records in sections.items() if group != "edges" for r in records}
    if any(not re.fullmatch("[a-zA-Z0-9_-]+", key) for key in items):
        raise ValueError("Invalid catalog ID")

    def link(key):
        return f'<a href="#{key}">{escape(title(items[key]))}</a>'

    def links(ids):
        return "<ul>" + "".join(f"<li>{link(key)}</li>" for key in dict.fromkeys(ids)) + "</ul>"

    out = ['<!doctype html><html lang="el"><meta charset="utf-8">',
           '<meta name="viewport" content="width=device-width,initial-scale=1">',
           '<meta name="referrer" content="no-referrer">',
           '<meta http-equiv="Content-Security-Policy" content="default-src \'none\'; style-src \'unsafe-inline\'">',
           '<title>Δικαιώματα · Φάκελος νομικού ελέγχου</title>', f"<style>{STYLE}</style>",
           '<body id="top"><header><h1>Φάκελος νομικού ελέγχου</h1>',
           '<aside>Έκδοση εργασίας. Η καταγραφή δεν αποτελεί νομική έγκριση. '
           'Ελέγξτε τις προϋποθέσεις, τις εξαιρέσεις, τον αποδέκτη και το κείμενο σε κάθε γλώσσα. '
           'Ανοίξτε την επίσημη πηγή για να επιβεβαιώσετε τι ισχύει σήμερα.</aside>',
           f'<p>Κατάλογος {escape(catalog["catalog_version"])} · {escape(catalog["status"])}</p>',
           f'<small>Git · {revision}</small><small>SHA-256 καταλόγου · {digest}</small>',
           f'<small>SHA-256 καταλόγου και μεταφράσεων για έλεγχο · {review_digest(catalog, packs)}</small><nav>']
    out.extend(f'<a href="#{group}">{label} ({len(sections[group])})</a>' for group, label in GROUPS.items())
    out.append('</nav></header>')
    for group, records in sections.items():
        out.append(f'<h2 id="{group}">{GROUPS[group]}</h2>')
        if group != "edges":
            out.append(panel("Ευρετήριο", links(r["id"] for r in records)))
        for index, item in enumerate(records):
            key = item.get("id", f"edge-{index}")
            out.append(f'<article id="{key}"><small>{key} · {index + 1}/{len(records)}</small>')
            if group == "edges":
                out.append(f'<h3>{link(item["from"])} → {link(item["to"])}</h3>')
            else:
                out.append(f"<h3>{escape(title(item))}</h3>")
            for field in ("summary_el", "next_step_el", "body_el", "legal_reference"):
                if item.get(field):
                    out.append(f'<pre>{escape(item[field])}</pre>')
            if group == "procedures":
                out.append("<p>Φορέας στο αρχείο · " + link(item["authority_id"]) + "</p>")
                if item.get("template_id"):
                    out.append("<p>Υπόδειγμα · " + link(item["template_id"]) + "</p>")
                for field in ("warnings_el", "exclusions_el", "evidence_checklist_el"):
                    out.extend(f'<p>• {escape(text)}</p>' for text in item.get(field, []))
                walk = item.get("walkthrough")
                if walk:
                    out.append("<strong>" + ("Ανά περίπτωση" if walk["alternatives"] else "Βήματα") + "</strong>")
                    for pos, entry in enumerate(walk["items"], 1):
                        prefix = "•" if walk["alternatives"] else f"{pos}."
                        out.append(f'<p>{prefix} {escape(entry["text_el"])}</p>' + links(entry["source_ids"]))
                        if "link_id" in entry:
                            key = entry["link_id"]
                            target = link(key)
                            if article := entry.get("link_article"):
                                note = next(n for n in items[key]["provisions"] if n["article"] == article)
                                target += f' · Άρθρο {escape(article)} · Σελίδα {int(note["page"])}'
                            out.append("<small>Σύνδεσμος στο βήμα · " + target + "</small>")
                for note in item.get("explanations", []) + item.get("advice", []):
                    description = "Διευκρίνιση" if "given" in note else "Λόγος αποκλεισμού"
                    values = [f"{k} = {v}" for k, v in note.get("given", {}).items()]
                    values.append(note["fact_key"] + " = " + note["answer"])
                    condition = escape(description + " · " + ", ".join(values))
                    if note["requires"]:
                        condition += " · " + escape(", ".join(note["requires"]))
                    out.append(f'<aside><strong>{escape(note["headline_el"])}</strong><small>{condition}</small>'
                               f'<p>{escape(note["reason_el"])}</p><p>{escape(note["next_el"])}</p>'
                               f'{links(note["source_ids"])}</aside>')
                deadline = item.get("deadline_rule")
                if deadline:
                    status = "Δηλωμένη ως ελεγμένη" if deadline["is_verified"] else "Χωρίς επιβεβαίωση"
                    out.append(f'<aside>Προθεσμία · {status}<br>{escape(deadline["note_el"])}'
                               f'{links(deadline["source_ids"])}</aside>')
            if item.get("source_ids"):
                out.append(links(item["source_ids"]))
            if group == "sources" and item["url"].startswith("https://"):
                out.append(f'<a href="{escape(item["url"])}" rel="noreferrer">Ανάγνωση στην επίσημη σελίδα</a>')
                for note in item.get("provisions", []):
                    page = note["page"]
                    label = "Ενοποιημένο κείμενο" if (item.get("celex") or "").startswith("0") else "Πρωτότυπο"
                    url = item["url"].partition("#")[0] + f"#page={page}"
                    ident = f'{key}-article-{note["article"]}'
                    out.append(f'<section id="{escape(ident)}"><h4>Άρθρο {escape(note["article"])}</h4>'
                               f'<p>{escape(note["text_el"])}</p>'
                               f'<a href="{escape(url)}" rel="noreferrer">{label} · Σελίδα {page}</a>')
                    if note.get("guide_ids"):
                        heading = "Σχετικός οδηγός" if len(note["guide_ids"]) == 1 else "Σχετικοί οδηγοί"
                        out.append(f"<h5>{heading}</h5>" + links(note["guide_ids"]))
                    if note.get("introduced_by"):
                        out.append("<h5>Διάταξη που πρόσθεσε το άρθρο</h5>" + links([note["introduced_by"]]))
                    if note.get("read_with"):
                        other = [key for key in note["read_with"] if key != note.get("introduced_by")]
                        if other:
                            out.append(links(other))
                    for code, label in {"en": "English", **LANGUAGES}.items():
                        line = note["text_en"]
                        rendered = line if code == "en" else packs[code][line]
                        out.append(panel(label, f'<p lang="{code}">{escape(rendered)}</p>'))
                    out.append("</section>")
            # Article translations are paired with the specific Greek text and
            # PDF page above. The review digest still covers every line.
            lines = english_fields(item | {"provisions": []})
            if lines:
                for code, label in {"en": "English", **LANGUAGES}.items():
                    translated = lines if code == "en" else [
                        "\n".join(line if not needs_translation(line)
                                  else packs[code][line] for line in text.split("\n")) for text in lines
                    ]
                    out.append(panel(label, f'<pre lang="{code}">' + escape("\n\n".join(translated)) + "</pre>"))
            source = escape(json.dumps(item, ensure_ascii=False, indent=2))
            out.append(panel("Πλήρης εγγραφή", f"<pre>{source}</pre>"))
            out.append(f'<nav><a href="#{group}">{GROUPS[group]}</a><a href="#top">Αρχή</a></nav></article>')
    return "".join(out) + "</body></html>\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, required=True, help="New .html file outside the repository")
    path = parser.parse_args().out.resolve()
    if path.is_relative_to(ROOT) or path.suffix.lower() != ".html":
        parser.error("Keep review material outside the checkout")
    revision = git("rev-parse", "--verify", "refs/heads/main").decode().strip()
    page = render(revision)
    with path.open("x", encoding="utf-8", newline="\n") as file:
        file.write(page)
    print(f"Review copy for {revision}. {page.count('<article ')} entries.")


if __name__ == "__main__":
    main()
