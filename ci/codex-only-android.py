"""Materialize the Codex-only Android release inputs."""
import pathlib
import sys
import xml.etree.ElementTree as ET

ANDROID = "http://schemas.android.com/apk/res/android"
DISABLED = (".WidgetProviderPicker", ".QuotaWidget$Switcher", ".CopilotWidget",
            ".CopilotActivity", ".CopilotRefreshJob")
ET.register_namespace("android", ANDROID)

def main(source, manifest, flags):
    tree = ET.parse(source)
    app = tree.getroot().find("application")
    if app is None:
        raise ValueError("Missing manifest application")
    for name in DISABLED:
        matches = [element for element in app if element.get("{" + ANDROID + "}name") == name]
        if len(matches) != 1:
            raise ValueError("Unexpected manifest registration: " + name)
        app.remove(matches[0])
    tree.write(manifest, encoding="utf-8", xml_declaration=True)
    pathlib.Path(flags).write_text(
        '<resources><bool name="multi_provider_enabled">false</bool></resources>\n',
        encoding="utf-8",
    )

if __name__ == "__main__":
    main(*sys.argv[1:])
