import unittest
import xml.etree.ElementTree as ET
from check_android_security import inspect


def sample(component="", attrs='android:allowBackup="false" android:usesCleartextTraffic="false"'):
    return ET.fromstring(
        '<manifest xmlns:android="http://schemas.android.com/apk/res/android">'
        f'<application {attrs}>{component}</application></manifest>'
    )


class ManifestSecurityTest(unittest.TestCase):
    def test_allowed_launcher_and_permission_bound_tile(self):
        manifest = sample(
            '<activity android:name=".MainActivity" android:exported="true"/>'
            '<service android:name=".CodexQuickTile" android:exported="true" '
            'android:permission="android.permission.BIND_QUICK_SETTINGS_TILE"/>'
        )
        self.assertEqual(inspect(manifest), [])

    def test_export_regressions(self):
        for component in (
            '<activity android:name=".Fixture" android:exported="true"/>',
            '<provider android:name=".Fixture"/>',
            '<service android:name=".CodexQuickTile" android:exported="true"/>',
        ):
            with self.subTest(component=component):
                self.assertEqual(len(inspect(sample(component))), 1)

    def test_application_flags(self):
        attrs = ('android:allowBackup="true" android:usesCleartextTraffic="true" '
                 'android:debuggable="true"')
        self.assertEqual(len(inspect(sample(attrs=attrs))), 3)


if __name__ == "__main__":
    unittest.main()
