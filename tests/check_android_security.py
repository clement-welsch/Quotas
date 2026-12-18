"""Defensive checks for the checked-in Quotas Android manifest."""
import argparse
import sys
import xml.etree.ElementTree as ET

A = "{http://schemas.android.com/apk/res/android}"
COMPONENTS = {"activity", "activity-alias", "service", "receiver", "provider"}
TILE_PERMISSION = "android.permission.BIND_QUICK_SETTINGS_TILE"
EXPORTED = {"activity": {".MainActivity"}, "service": {".CodexQuickTile"}}


def inspect(root):
    errors = []
    app = root.find("application")
    if root.tag != "manifest" or app is None:
        return ["Expected an Android manifest with an application element."]
    for name in ("allowBackup", "usesCleartextTraffic"):
        if app.get(A + name) != "false":
            errors.append(f"Application must explicitly set {name}=false.")
    if app.get(A + "debuggable") not in (None, "false"):
        errors.append("Application must not enable debugging.")
    for component in app:
        if component.tag not in COMPONENTS:
            continue
        name = component.get(A + "name", "(unnamed)")
        exported = component.get(A + "exported")
        if exported not in {"true", "false"}:
            errors.append(f"{name}: declare exported explicitly.")
        elif exported == "true":
            if name not in EXPORTED.get(component.tag, set()):
                errors.append(f"{name}: exported component needs security review.")
            elif name == ".CodexQuickTile" and component.get(A + "permission") != TILE_PERMISSION:
                errors.append("The exported Codex tile must require Android's tile binding permission.")
    return errors


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", nargs="?", default="AndroidManifest.xml")
    args = parser.parse_args()
    try:
        errors = inspect(ET.parse(args.manifest).getroot())
    except (OSError, ET.ParseError):
        print("Cannot read valid Android manifest XML.", file=sys.stderr)
        return 1
    for error in errors:
        print(error, file=sys.stderr)
    if errors:
        return 1
    print("Android manifest security checks passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
