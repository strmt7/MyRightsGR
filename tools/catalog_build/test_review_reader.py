"""Verify the offline reader covers exact committed records, including translations."""
from html.parser import HTMLParser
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
