import runpy
import unittest
from pathlib import Path

validate = runpy.run_path(str(Path(__file__).with_name("check-aab-manifest.py")))["validate"]


class ManifestTests(unittest.TestCase):
    manifest = b"""<manifest xmlns:android="http://schemas.android.com/apk/res/android"
        package="fr.widget.quotas" android:versionCode="8">
        <uses-sdk android:targetSdkVersion="35"/>
        <application/>
    </manifest>"""

    def test_release(self):
        validate(self.manifest, "fr.widget.quotas", 35, 8)

    def test_expected_metadata(self):
        for args in [("fr.widget.quotas.test", 35, 8), ("fr.widget.quotas", 36, 8),
                     ("fr.widget.quotas", 35, 9)]:
            with self.subTest(args=args), self.assertRaises(ValueError):
                validate(self.manifest, *args)

    def test_debuggable(self):
        with self.assertRaises(ValueError):
            validate(self.manifest.replace(b"<application/>", b'<application android:debuggable="true"/>'),
                     "fr.widget.quotas", 35, 8)


if __name__ == "__main__":
    unittest.main()
