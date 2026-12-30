"""Verify the offline reader covers exact committed records, including translations."""
from html import escape
from html.parser import HTMLParser
from pathlib import Path
from unittest.mock import patch
import json
import unittest

import review_reader as reader


class Contents(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = set()
        self.references = set()
        self.records = []
        self.pre = None

    def handle_starttag(self, tag, attrs):
        info = dict(attrs)
        if "id" in info:
            key = info["id"]
            if key in self.ids:
                raise ValueError(f"Duplicate ID: {key}")
            self.ids.add(key)
        if tag == "a":
            target = info["href"]
            if target.startswith("#"):
                self.references.add(target[1:])
            elif not target.startswith("https://"):
                raise ValueError("Unexpected external destination")
        if tag == "pre":
            self.pre = ""

    def handle_data(self, data):
        if self.pre is not None:
            self.pre += data

    def handle_endtag(self, tag):
        if tag == "pre":
            if self.pre.startswith('{\n  "'):
                self.records.append(json.loads(self.pre))
            self.pre = None


class ReviewReaderTest(unittest.TestCase):
    def test_candidate_articles_include_the_right_page_and_every_language(self):
        def read_assets(rev, filename):
            return (Path(reader.ROOT) / "apps/android/app/src/main/assets" / filename).read_bytes()

        with patch.object(reader, "read", side_effect=read_assets):
            rendered = reader.render("working")
        sources = json.loads(read_assets("", "catalog.json"))["sources"]
        packs = {code: json.loads(read_assets("", f"languages/{code}.json")) for code in reader.LANGUAGES}
        count = 0
        for source in sources:
            for note in source.get("provisions", []):
                count += 1
                marker = f'<section id="{source["id"]}-article-{note["article"]}">'
                self.assertEqual(rendered.count(marker), 1)
                block = rendered.partition(marker)[2].partition("</section>")[0]
                self.assertIn(escape(source["url"].split("#")[0] + "#page=" + str(note["page"])), block)
                self.assertEqual("introduced_by" in note, "Διάταξη που πρόσθεσε το άρθρο" in block)
                for guide in note["guide_ids"]:
                    self.assertIn(f'href="#{guide}"', block)
                for other in note.get("read_with", []):
                    self.assertIn(f'href="#{other}"', block)
                for line in (note["text_el"], note["text_en"], *(p[note["text_en"]] for p in packs.values())):
                    self.assertIn(escape(line), block)
        self.assertGreater(count, 0)
        contents = Contents()
        contents.feed(rendered)
        contents.close()
        self.assertFalse(contents.references - contents.ids)

    def test_links_and_exact_records(self):
        rev = reader.git("rev-parse", "HEAD").decode().strip()
        catalog = json.loads(reader.read(rev, "catalog.json"))
        contents = Contents()
        document = reader.render(rev)
        packs = {language: json.loads(reader.read(rev, f"languages/{language}.json"))
                 for language in reader.LANGUAGES}
        self.assertIn(reader.review_digest(catalog, packs), document)
        contents.feed(document)
        contents.close()
        self.assertFalse(contents.references - contents.ids)
        self.assertEqual(contents.records, [r for key in reader.GROUPS for r in catalog[key]])


if __name__ == "__main__":
    unittest.main()
