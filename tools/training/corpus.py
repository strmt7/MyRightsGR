"""Build synthetic, source-bound candidate examples. No chats, cases or OCR."""
from __future__ import annotations

import hashlib
import json
import re
import sys
import unicodedata
from dataclasses import asdict, dataclass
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


def prepare(archive: Path | None = None):
    refs = selection()
    sources = {s["id"]: s for s in json.loads((PROJECT / "data/sources/sources.json").read_bytes())}
    procedures = {p["id"]: p for p in json.loads((PROJECT / "data/procedures/procedures.json").read_bytes())}
    # The cheap schema-only path is for tests. Training always requires fresh
    # comparisons with the register, read-only database and original PDF bytes.
    index = export_gazette.build(archive, CUTOFF) if archive is not None else None
    train = list(articles(read("reading.json"), refs, sources, procedures, index))
    train += list(conversation(read("dialogues.json")))
    probe = list(conversation(read("evaluation.json"), True))
    validate_splits(train, probe)
    return train, probe, {
        "train": len(train), "probe": len(probe), "cutoff": CUTOFF.isoformat(),
        "laws": len(refs), "references": sum(len(r) for r in refs.values()),
        "index": hashlib.sha256(index).hexdigest() if index is not None else None,
        "train_sha256": fingerprint([asdict(s) for s in train]),
        "probe_sha256": fingerprint([asdict(s) for s in probe]),
    }
