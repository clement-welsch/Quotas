import tempfile
import unittest
from pathlib import Path

from check_localization import REQUIRED_FILES, check


class LocalizationTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        for filename in REQUIRED_FILES["values-fr"] - {"settings_strings.xml"}:
            self.put("values-fr", "", filename)

    def put(self, directory, body, filename="settings_strings.xml"):
        path = self.root / directory / filename
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(f"<resources>{body}</resources>", encoding="utf-8")

    def test_reordered_arguments_and_untranslated_legacy_fallback(self):
        self.put("values", '<string name="x">%1$s %2$d %%</string>')
        self.put("values", '<string name="legacy">Fallback</string>', "legacy.xml")
        self.put("values-fr", '<string name="x">%2$d %1$s %%</string>')
        self.assertEqual(check(self.root), [])

    def test_wrong_placeholders_and_missing_keys(self):
        self.put("values", '<string name="x">%1$d</string><string name="y">Other</string>')
        self.put("values-fr", '<string name="x">%1$s</string><string name="z">Extra</string>')
        self.put("values-night", '<string name="x">Not a locale</string>')
        errors = "\n".join(check(self.root))
        for expected in ("missing y", "placeholder mismatch", "z has no default"):
            self.assertIn(expected, errors)
        self.assertEqual(len(check(self.root)), 3)

    def test_plurals_allow_locale_specific_quantities(self):
        self.put("values", '<plurals name="x"><item quantity="other">%1$d</item></plurals>')
        self.put("values-fr", '<plurals name="x"><item quantity="one">%1$d</item>'
                 '<item quantity="other">%1$d</item></plurals>')
        self.assertEqual(check(self.root), [])
        self.put("values-fr", '<plurals name="x"><item quantity="one">%1$d</item></plurals>')
        self.assertIn("no 'other'", "\n".join(check(self.root)))

    def test_demo_cannot_silently_fall_back_to_english_in_french(self):
        self.put("values", '<string name="settings">Settings</string>')
        self.put("values-fr", '<string name="settings">Paramètres</string>')
        self.put("values", '<string name="demo_exit">Exit the demo</string>', "demo_strings.xml")
        self.assertIn("values-fr: missing demo_exit", check(self.root))
        self.put("values-fr", '<string name="demo_exit">Quitter la démo</string>', "demo_strings.xml")
        self.assertEqual(check(self.root), [])

    def test_advertised_locale_must_translate_every_key(self):
        self.put("values", '<string name="x">Default</string>', "legacy.xml")
        self.put("values-fr", "")
        config = self.root / "xml" / "app_locales.xml"
        config.parent.mkdir()
        config.write_text('<locale-config xmlns:android="http://schemas.android.com/apk/res/android">'
                          '<locale android:name="pt-BR" /></locale-config>', encoding="utf-8")
        self.assertIn("values-pt-rBR: missing advertised translation", check(self.root))
        self.put("values-pt-rBR", "")
        self.assertIn("values-pt-rBR: missing x", check(self.root))
        self.put("values-pt-rBR", '<string name="x">Traduzido</string>')
        self.assertEqual(check(self.root), [])

    def test_script_code_and_arabic_plural_forms_are_checked(self):
        default = '<plurals name="readings"><item quantity="other">%1$d</item></plurals>'
        self.put("values", default, "history_strings.xml")
        self.put("values-fr", "")
        self.put("values-b+zh+Hans", default, "history_strings.xml")
        self.put("values-ar", '<plurals name="readings"><item quantity="other">%1$d</item>'
                 '<item quantity="few">%1$d</item></plurals>', "history_strings.xml")
        config = self.root / "xml" / "app_locales.xml"
        config.parent.mkdir()
        config.write_text('<locale-config xmlns:android="http://schemas.android.com/apk/res/android">'
                          '<locale android:name="zh-Hans" /><locale android:name="ar" />'
                          '</locale-config>', encoding="utf-8")
        self.assertEqual(check(self.root), [])
        self.put("values-b+zh+Hans", "", "history_strings.xml")
        self.assertIn("values-b+zh+Hans: missing readings", check(self.root))

    def test_invalid_xml_duplicate_and_missing_locale_file(self):
        self.put("values", '<string name="x">Default</string>')
        self.assertIn("missing required translation file", "\n".join(check(self.root)))
        self.put("values-fr", '<string name="x">Traduit</string><string name="x">Double</string>')
        self.put("values-fr", "<string>", "broken.xml")
        errors = "\n".join(check(self.root))
        self.assertIn("duplicate key", errors)
        self.assertIn("broken.xml", errors)


if __name__ == "__main__":
    unittest.main()
