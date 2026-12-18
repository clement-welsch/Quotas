"""Check the base manifest of a release AAB using a local bundletool JAR."""
import argparse
import subprocess
import sys
import xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"


def validate(xml, package, target_sdk, version_code):
    root = ET.fromstring(xml)
    sdk = root.find("uses-sdk")
    application = root.find("application")
    if (root.tag != "manifest" or root.get("package") != package
            or root.get(ANDROID + "versionCode") != str(version_code)
            or sdk is None or sdk.get(ANDROID + "targetSdkVersion") != str(target_sdk)):
        raise ValueError("base manifest package, target SDK or version code does not match")
    if application is None or application.get(ANDROID + "debuggable", "false") != "false":
        raise ValueError("missing application or explicitly non-release debug flag")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bundletool", required=True, help="Local bundletool all-in-one JAR")
    parser.add_argument("--bundle", required=True)
    parser.add_argument("--package", required=True)
    parser.add_argument("--target-sdk", type=int, required=True)
    parser.add_argument("--version-code", type=int, required=True)
    args = parser.parse_args()
    if args.target_sdk < 1 or args.version_code < 1:
        parser.error("target SDK and version code must be positive")
    command = ["java", "-jar", args.bundletool]
    try:
        subprocess.run(command + ["validate", "--bundle=" + args.bundle], check=True)
        result = subprocess.run(command + ["dump", "manifest", "--module=base", "--bundle=" + args.bundle],
                                check=True, capture_output=True)
        validate(result.stdout, args.package, args.target_sdk, args.version_code)
    except (OSError, subprocess.CalledProcessError, ValueError, ET.ParseError) as error:
        print(f"AAB verification failed: {error}", file=sys.stderr)
        return 1
    print("AAB structure and base manifest accepted.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
