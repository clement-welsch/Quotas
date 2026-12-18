import tempfile
import unittest
from pathlib import Path

from check_free_app import check_manifest


class FreeAppTest(unittest.TestCase):
    def manifest(self, body):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "AndroidManifest.xml"
            path.write_text('<manifest xmlns:a="http://schemas.android.com/apk/res/android">'
                            + body + "</manifest>", encoding="utf-8")
            return check_manifest(path)

    def test_normal_network_permission(self):
        self.assertEqual(self.manifest('<uses-permission a:name="android.permission.INTERNET"/>'), [])

    def test_blocks_monetization_and_ad_services(self):
        result = self.manifest('<uses-permission-sdk-23 a:name="com.android.vending.BILLING"/>'
                               '<uses-permission a:name="android.permission.ACCESS_ADSERVICES_TOPICS"/>'
                               '<application><provider a:name="com.google.android.gms.ads.MobileAdsInitProvider"/>'
                               '</application>')
        self.assertEqual(result, ["android.permission.ACCESS_ADSERVICES_TOPICS",
                                  "com.android.vending.BILLING",
                                  "com.google.android.gms.ads.MobileAdsInitProvider"])
