"""Guard the Quotas Android manifest against common ads and billing integrations."""

import argparse
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ANDROID_NAME = "{http://schemas.android.com/apk/res/android}name"
BLOCKED_PERMISSIONS = {
    "com.android.vending.BILLING",
    "com.google.android.gms.permission.AD_ID",
}
BLOCKED_PREFIXES = (
    "android.permission.ACCESS_ADSERVICES_",
    "com.android.billingclient.",
    "com.google.android.gms.ads.",
    "com.google.android.ads.",
    "com.google.ads.",
    "com.applovin.",
    "com.unity3d.ads.",
    "com.facebook.ads.",
)


def check_manifest(path):
    manifest = ET.parse(path).getroot()
    if manifest.tag != "manifest":
        raise ValueError("expected an Android manifest")
    names = {node.attrib.get(ANDROID_NAME, "") for node in manifest.iter()}
    return sorted(name for name in names
                  if name in BLOCKED_PERMISSIONS or name.startswith(BLOCKED_PREFIXES))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path)
    args = parser.parse_args()
    try:
        blocked = check_manifest(args.manifest)
    except (OSError, ET.ParseError, ValueError) as error:
        print(f"Cannot validate {args.manifest}: {error}", file=sys.stderr)
        return 1
    if blocked:
        print("Unexpected ads or billing integration: " + ", ".join(blocked), file=sys.stderr)
        return 1
    print("No known ads or billing declarations found.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
