"""Build synthetic, source-bound candidate examples. No chats, cases or OCR."""
from __future__ import annotations

import hashlib
import json
import re
import sys
import unicodedata
from dataclasses import asdict, dataclass, replace
from datetime import date
from pathlib import Path

HERE = Path(__file__).resolve().parent
PROJECT = HERE.parents[1]
sys.path.insert(0, str(PROJECT / "tools/ingest"))
import export_gazette
from gazette_scope import ENTRY, HEADER, selection, validate

CUTOFF = date(2026, 12, 27)
READ = {
    "el": "Βοήθησε τον αναγνώστη να βρει τη διάταξη στον οδηγό. Χρησιμοποίησε μόνο τις παραπομπές που δίνονται. "
          "Απάντησε σύντομα και φυσικά στα ελληνικά, στον πληθυντικό. Αν κάτι λείπει, πες το. "
          "Μην αποφασίσεις αν υπάρχει δικαίωμα ή αν πέρασε μια προθεσμία.",
    "en": "Help the reader find the provision in the guide. Cite only the references supplied. "
          "Answer briefly in plain English. Say when information is missing. "
          "Do not decide eligibility or calculate a deadline.",
}
TALK = {
    "el": "Απάντησε σύντομα και φυσικά στα ελληνικά. Μίλησε στον πληθυντικό. "
          "Μείνε σε όσα είπα και κράτησε τις τελευταίες διορθώσεις μου. "
          "Μια υπόσχεση δεν σημαίνει ότι το πρόβλημα λύθηκε. Μη ζητήσεις προσωπικά στοιχεία. "
          "Μην κάνεις νομική εκτίμηση.",
    "en": "Answer the last question in plain English using only the facts I gave you, including my corrections. "
          "A draft is not a sent message. A promise is not a result. "
          "Do not ask for personal details or give legal advice.",
}


@dataclass(frozen=True)
class Sample:
    name: str
    task: str
    language: str
    instruction: str
    turns: tuple[str, ...]  # alternating user and assistant, only the last answer is a target
    source: str = ""
    digest: str = ""
    required: tuple[str, ...] = ()
    forbidden: tuple[str, ...] = ()
    evidence: str = ""

    def messages(self):
        return [{"role": "system", "content": self.instruction}] + [
            {"role": ("user", "assistant")[i % 2], "content": t} for i, t in enumerate(self.turns)
        ]


def fingerprint(obj) -> str:
    return hashlib.sha256(json.dumps(obj, sort_keys=True, ensure_ascii=False,
                                     separators=(",", ":"), allow_nan=False).encode()).hexdigest()


def read(name):
    return json.loads((HERE / name).read_bytes())


def normalize(text):
    return "".join(c for c in unicodedata.normalize("NFD", text.casefold()) if c.isalnum())


def validate_splits(train, probe):
    if not train or not probe:
        raise ValueError("Both training and evaluation inputs are required")
    labels, prompts, examples = set(), set(), set()
    for part in (train, probe):
        for sample in part:
            if (not re.fullmatch(r"[a-z0-9_]{2,90}", sample.name) or sample.name in labels
                    or sample.language not in READ or len(sample.turns) not in (2, 4, 6, 8)):
                raise ValueError(f"Unknown, duplicate or incomplete example: {sample.name}")
            labels.add(sample.name)
            for text in (sample.instruction, *sample.turns):
                if (not isinstance(text, str) or not text.strip() or len(text.encode()) > 3900
                        or re.search(r"[<>@\x00-\x08]|\d{8,}", text)):
                    raise ValueError(f"Unexpected example text: {sample.name}")
            last = normalize(sample.turns[-2])
            full = tuple(normalize(t) for t in sample.turns[:-1])
            if not last or last in prompts or full in examples:
                raise ValueError(f"Duplicate question: {sample.name}")
            prompts.add(last)
            examples.add(full)
    # A probe must not also be an earlier turn in a training dialogue.
    observed = {normalize(t) for s in train for t in s.turns}
    if any(normalize(t) in observed for s in probe for t in s.turns):
        raise ValueError("Training and evaluation share an utterance")
    for s in probe:
        if not s.required or not all(isinstance(t, str) and normalize(t) for t in s.required + s.forbidden):
            raise ValueError(f"Missing evaluation controls: {s.name}")
        if not screen(s, s.turns[-1])["matches"]:
            raise ValueError(f"Reference does not satisfy its own controls: {s.name}")


def screen(sample, text):
    norm = normalize(text)
    missing = [k for k in sample.required if normalize(k) not in norm]
    extra = [k for k in sample.forbidden if normalize(k) in norm]
    allowed = set(re.findall(r"\d+", " ".join((sample.instruction, *sample.turns[:-1]))))
    invented = sorted(set(re.findall(r"\d+", text)) - allowed)
    return dict(matches=bool(norm) and not (missing or extra or invented),
                missing=missing, forbidden=extra, unsupported_numbers=invented)


def articles(rows, refs, sources, procedures, index=None):
    by_key = {r.source: (n, r) for n, items in refs.items() for r in items}
    if len(rows) != len(by_key) or {r["source"] for r in rows} != by_key.keys():
        raise ValueError("Missing, duplicate or unrelated training source")
    if index is not None:
        validate(index, refs)
        if HEADER.unpack_from(index)[1] != int(CUTOFF.strftime("%Y%m%d")):
            raise ValueError("Archive cutoff changed")
        locations = {n: (day, issue, first, pages) for n, day, issue, first, pages in
                     ENTRY.iter_unpack(index[HEADER.size:-64])}
    for row in rows:
        key = row["source"]
        law, ref = by_key[key]
        source = sources[key]
        if (row["law"] != f"{law}/{ref.year}" or type(row["page"]) is not int
                or row["page"] != (ref.page or 1)
                or source["reuse_status"] != "public_domain_statute_reference"
                or source["content_hash"] != "sha256:" + ref.sha):
            raise ValueError(f"Changed citation or unapproved type of input: {key}")
        for lang in READ:
            title = source["title_" + lang]
            note = source["legal_reference" + ("" if lang == "el" else "_en")]
            topics = list(dict.fromkeys(procedures[k]["title_" + lang] for k in ref.procedures))
            context = [title, note, " · ".join(topics[:2])]
            if index is not None:
                day, issue, first, pages = locations[law]
                page = ref.page or first
                if row["page"] != page or not first <= page <= pages:
                    raise ValueError(f"Changed PDF page: {key}")
                date_text = f"{day % 100:02d}/{day // 100 % 100:02d}/{day // 10000}"
                context.append(f"ΦΕΚ Α΄ {issue}, {date_text} · PDF {page}" if lang == "el" else
                               f"Government Gazette A {issue}, {date_text} · PDF {page}")
            question, answer = row[lang]
            if row["law"] not in answer or row["law"] not in title:
                raise ValueError(f"Missing citation: {key} {lang}")
            yield Sample(key + "_" + lang, "locator", lang, "\n".join([READ[lang], *context]),
                         (question, answer), key, ref.sha)


EXPLAIN = {
    "el": "Απάντησε φυσικά στα ελληνικά, στον πληθυντικό. Χρησιμοποίησε μόνο το σημείωμα του οδηγού "
          "και όσα είπε ο συνομιλητής. Κράτησε τις προϋποθέσεις και την πιο πρόσφατη διόρθωση. "
          "Αν κάτι λείπει, πες τι χρειάζεται. Μη βγάλεις απόφαση για την υπόθεση.",
    "en": "Answer briefly in everyday English using only the supplied guide note and what the reader said. "
          "Keep conditions and corrections intact. If information is missing, explain what is needed. "
          "Do not decide the person's case.",
}


def passage_id(key, article, lang):
    return f"{key}_art_{article.encode('utf-8').hex()}_{lang}"


def passages(rows, sources, procedures, archive=None):
    """Match authored Q&A to each precise, cited PDF passage and any companion sources."""
    import check_sources

    linked = {name: set(p["source_ids"]) for name, p in procedures.items()}
    notes = {(key, note["article"]): note
             for key, source in sources.items() for note in source.get("provisions", [])}
    if (not notes or len(notes) != len(rows)
            or len(notes) != sum(len(s.get("provisions", [])) for s in sources.values())
            or {(row["source"], row["article"]) for row in rows} != notes.keys()):
        raise ValueError("Missing, duplicate or unbound provision example")
    selected = {}
    seen = set()
    for (key, article), note in notes.items():
        others = note.get("read_with", [])
        assigned = note.get("guide_ids")
        if (not isinstance(assigned, list) or not 1 <= len(assigned) <= 12
                or not isinstance(others, list) or len(others) > 4
                or any(not isinstance(name, str) or not name.strip() for name in assigned + others)
                or key in others or len(others) != len(set(others)) or len(assigned) != len(set(assigned))
                or not all({key, *others} <= linked.get(name, set()) for name in assigned)
                or not check_sources.valid_insertion(sources[key], note, sources)):
            raise ValueError("Unrelated companion source")
        for record_id in [key, *others]:
            source = sources.get(record_id)
            if (not source or source.get("reuse_status") != "public_domain_statute_reference"
                    or source.get("media_type", "application/pdf") != "application/pdf"
                    or not re.fullmatch("sha256:[0-9a-f]{64}", source["content_hash"])
                    or not (check_sources.GREEK_PUBLICATION.fullmatch(source["url"])
                            or check_sources.eu_document(source))):
                raise ValueError(f"Unverified provision input: {record_id}")
            selected[record_id] = source
        edition = (sources[key]["content_hash"], article)
        if edition in seen:
            raise ValueError("Ambiguous article in this document")
        seen.add(edition)
    if archive is not None and check_sources.check_archive(archive, list(selected.values())):
        raise ValueError("Article PDF or page could not be verified")

    for row in rows:
        key, article = row["source"], row["article"]
        note = notes[key, article]
        source = selected[key]
        if (type(row["page"]) is not int or row["page"] != note["page"]
                or not 1 <= row["page"] <= 99999
                or not re.fullmatch(r"[1-9][0-9]{0,3}(?:[Α-ΡΣ-Ω]{1,3}|[A-Z]{1,3})?", article)):
            raise ValueError(f"Article location changed: {key}")
        related = [selected[k] for k in note.get("read_with", [])]
        for lang in EXPLAIN:
            title = "title_" + lang
            text = note["text_" + lang]
            if not isinstance(text, str) or not text.strip():
                raise ValueError("Missing article text")
            label = "Άρθρο" if lang == "el" else "Article"
            if not isinstance(row[lang], list):
                raise ValueError("Invalid training dialogue")
            question = tuple(row[lang])
            if not question or len(question) % 2:
                raise ValueError("Missing answer")
            reference = f"{source[title]} · {label} {article} · PDF {note['page']}"
            context = [EXPLAIN[lang], reference, text, *(s[title] for s in related)]
            # Keep the original article and associated evidence bound even
            # when the reply is a short clarification with no repeated number.
            binding = fingerprint([source["url"], note, *[(s["id"], s["url"], s["content_hash"]) for s in related]])
            sample = Sample(passage_id(key, article, lang), "passage", lang, "\n".join(context), question,
                            key, source["content_hash"][7:], evidence=binding)
            if not screen(sample, question[-1])["matches"]:
                raise ValueError(f"Unsupported numbers in answer: {sample.name}")
            yield sample


def conversation(rows, evaluation=False):
    for row in rows:
        lang = row["lang"]
        context = row.get("context", "")
        system = (READ[lang] + "\n" + context) if context else TALK[lang]
        if context and not evaluation:
            raise ValueError("Training references must go through the checked law selection")
        yield Sample(row["id"], "evidence" if context else "dialogue", lang, system,
                     tuple(row["turns"]), required=tuple(row.get("required", ())),
                     forbidden=tuple(row.get("forbidden", ())))


def challenges(rows, passages):
    """Reuse the checked note, never the training question or answer."""
    by_name = {s.name: s for s in passages}
    for row in rows:
        names = {"id", "lang", "required", "forbidden", "turns"}
        if set(row) == names:
            yield from conversation([row], True)
            continue
        if set(row) != names | {"source", "article"}:
            raise ValueError("Invalid challenge fields")
        key = passage_id(row["source"], row["article"], row["lang"])
        if key not in by_name:
            raise ValueError("Unknown challenge provision")
        yield replace(by_name[key], name=row["id"], turns=tuple(row["turns"]),
                      required=tuple(row["required"]), forbidden=tuple(row["forbidden"]))


def validation_set(train, probe):
    """Use only the checked provision contexts or synthetic dialogue instructions."""
    explained = [s for s in train if s.task == "passage"]
    held = list(challenges(read("validation.json"), explained))
    validate_splits(train + probe, held)
    if {(s.task, s.language) for s in held} != {
            (task, lang) for task in ("passage", "dialogue") for lang in EXPLAIN}:
        raise ValueError("Expected both tasks and languages in validation")
    return held, fingerprint([asdict(s) for s in held])


def prepare(archive: Path | None = None):
    refs = selection()
    sources = {s["id"]: s for s in json.loads((PROJECT / "data/sources/sources.json").read_bytes())}
    procedures = {p["id"]: p for p in json.loads((PROJECT / "data/procedures/procedures.json").read_bytes())}
    # The cheap schema-only path is for tests. Training always requires fresh
    # comparisons with the register, read-only database and original PDF bytes.
    index = export_gazette.build(archive, CUTOFF) if archive is not None else None
    train = list(articles(read("reading.json"), refs, sources, procedures, index))
    explained = list(passages(read("provisions.json"), sources, procedures, archive))
    train += explained
    train += list(conversation(read("dialogues.json")))
    train += list(conversation(read("followups.json")))
    probe = list(conversation(read("evaluation.json"), True))
    probe += list(challenges(read("challenge.json"), explained))
    validate_splits(train, probe)
    return train, probe, {
        "train": len(train), "probe": len(probe), "cutoff": CUTOFF.isoformat(),
        "provisions": len(explained) // len(EXPLAIN),
        "passage_sources": len({s.source for s in explained}),
        "passage_files": len({s.digest for s in explained}),
        "passage_probes": sum(s.task == "passage" for s in probe),
        "laws": len(refs), "references": sum(len(r) for r in refs.values()),
        "index": hashlib.sha256(index).hexdigest() if index is not None else None,
        "train_sha256": fingerprint([asdict(s) for s in train]),
        "probe_sha256": fingerprint([asdict(s) for s in probe]),
    }
