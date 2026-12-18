"""Guard responsive RemoteViews resources; actual LockStar host QA remains physical."""

import pathlib
import re
import unittest
import xml.etree.ElementTree as ET


ROOT = pathlib.Path(__file__).resolve().parents[1]
ANDROID = "{http://schemas.android.com/apk/res/android}"


def resource(name):
    return ET.parse(ROOT / "res" / name).getroot()


def attrs(node, **expected):
    return {name: node.get(ANDROID + name) for name in expected}


class WidgetLayoutTests(unittest.TestCase):
    def assert_attrs(self, node, **expected):
        self.assertEqual(expected, attrs(node, **expected))

    def test_lockstar_measures_gauges_from_host_bounds(self):
        lock = resource("layout/codex_lock_widget.xml")
        self.assert_attrs(lock, layout_width="match_parent", layout_height="match_parent",
                          background="@android:color/transparent")
        row, status = lock
        self.assert_attrs(row, orientation="horizontal", layout_width="match_parent",
                          layout_height="0dp", layout_weight="1")
        self.assert_attrs(status, layout_height="wrap_content", visibility="gone")
        first, gap, last = row
        self.assert_attrs(gap, layout_width="@dimen/space_sm")
        for group in (first, last):
            self.assert_attrs(group, layout_width="0dp", layout_height="match_parent",
                              layout_weight="1")
            self.assert_attrs(group.find("ImageView"), layout_width="match_parent",
                              layout_height="match_parent", scaleType="fitCenter")

        # For this equal-weight/fitCenter hierarchy, the shorter dimension wins.
        def diameter(width, height, status_height=0):
            return min((width - 8) // 2, height - status_height)

        self.assertEqual(54, diameter(116, 68))
        self.assertEqual(54, diameter(116, 100))
        self.assertEqual(60, diameter(160, 60))
        self.assertEqual(76, diameter(160, 96))
        self.assertEqual(68, diameter(160, 84, 16))
        self.assertEqual(96, diameter(200, 104))

    def test_home_tracks_and_meter_children_have_no_fixed_width(self):
        for name in ("quota_widget.xml", "quota_widget_compact.xml"):
            layout = resource("layout/" + name)
            self.assert_attrs(layout, layout_width="match_parent")
            for segment in ("five", "week"):
                with self.subTest(layout=name, segment=segment):
                    row_id = "@+id/" + segment + "_row"
                    bar_id = "@+id/" + segment + "_bar"
                    row = layout.find(f"./LinearLayout[@{ANDROID}id='{row_id}']")
                    bar = row.find(f"./FrameLayout[@{ANDROID}id='{bar_id}']")
                    self.assert_attrs(row, layout_width="match_parent")
                    self.assert_attrs(bar, layout_width="match_parent")
        for name in ("normal", "attention", "critical", "depleted", "unavailable"):
            meter = resource(f"layout/meter_{name}.xml")
            self.assert_attrs(meter, layout_width="match_parent")

    def test_resize_callbacks_do_not_restart_refresh_work(self):
        provider = (ROOT / "src/fr/widget/quotas/QuotaWidget.java").read_text(encoding="utf-8")
        callback = re.search(r"void onAppWidgetOptionsChanged\([^)]*\)\s*\{([^}]+)\}", provider)
        self.assertIsNotNone(callback)
        self.assertIn("if (!(this instanceof LockScreen)) render(context, false);", callback[1])
        self.assertIn("new SizeF(210, 120)", provider)
        self.assertIn("new SizeF(240, 196)", provider)
        self.assertIn("new RemoteViews(sizes)", provider)
        self.assertIn("fits ? large : compact", provider)


if __name__ == "__main__":
    unittest.main()
