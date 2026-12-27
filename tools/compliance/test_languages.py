"""Exercise the language gate against altered copies of the packaged catalog."""
import json
import unittest
from pathlib import Path
from unittest.mock import patch

import check_all


class LanguageGateTest(unittest.TestCase):
    def altered_copy(self, locale, edits):
        original = Path.read_text
        target = check_all.ROOT / "apps/android/app/src/main/assets/languages" / f"{locale}.json"

        def read(path, *args, **kwargs):
            raw = original(path, *args, **kwargs)
            if path != target:
                return raw
            data = json.loads(raw)
            for prefix, replacement in edits.items():
                key, = [k for k in data if k.startswith(prefix)]
                data[key] = replacement
            return json.dumps(data, ensure_ascii=False)

        with patch.object(Path, "read_text", read):
            return check_all.check_languages()

    def test_correct_numbers_do_not_prove_correct_advice(self):
        issues = self.altered_copy("sr", {
            "Use 112 for emergencies": "Број је 112.",
            "This process doesn’t replace a court claim.": "Рокови за путовање.",
            "If your dispute is with an insurer,": "Отворите непостојећи мени.",
        })
        for guide in ("emergency_112", "hli_named_dispute", "bank_complaint_step1"):
            self.assertTrue(any(f"sr/proc_{guide}:" in issue for issue in issues), issues)

    def test_accidental_script_switch_in_word(self):
        issues = self.altered_copy("bg", {"No file picker is available.": "Изб\u006fр на файл."})
        self.assertTrue(any("bg: mixed Latin and Cyrillic" in issue for issue in issues), issues)

    def test_shipped_text_including_escaped_android_line_breaks(self):
        self.assertEqual([], check_all.check_languages())


if __name__ == "__main__":
    unittest.main()
