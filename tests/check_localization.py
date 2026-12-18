"""Check localized Android text resources without requiring the Android SDK."""

import argparse
import re
import sys
import xml.etree.ElementTree as ET
from collections import Counter
from pathlib import Path


LOCALE = re.compile(r"values-(?:b\+[\w+]+|[a-z]{2,3}(?:-r[A-Z]{2})?)(?:-|$)")
# These are release contracts, not a ban on Android's normal locale fallback.
REQUIRED_FILES = {
    "values-fr": {
        "demo_strings.xml",
        "quota_status_strings.xml",
        "settings_strings.xml",
        "threshold_tutorial_strings.xml",
        "window_threshold_strings.xml",
    },
}
# Require a complete translation before advertising a new locale in Android settings.
COMPLETE_LOCALES = {
    "ar": "values-ar", "de": "values-de", "es": "values-es", "ja": "values-ja",
    "pt-BR": "values-pt-rBR", "ru": "values-ru", "zh-Hans": "values-b+zh+Hans",
}
ANDROID_NAME = "{http://schemas.android.com/apk/res/android}name"
FORMAT = re.compile(r"%(?:(?P<index>[1-9]\d*)\$)?"
                    r"(?P<flags>[-#+0,(<]*)\d*(?:\.\d+)?"
                    r"(?P<conversion>[tT][a-zA-Z]|[bBhHsScCdoxXeEfgGaA%n])")
QUANTITIES = {"zero", "one", "two", "few", "many", "other"}


def signature(element):
    arguments = Counter()
    if element.get("formatted") == "false":
        return arguments
    implicit = 1
    previous = None
    for match in FORMAT.finditer("".join(element.itertext())):
        conversion = match["conversion"].lower()
        if conversion in {"%", "n"}:
            continue
        if "<" in match["flags"]:
            if previous is None:
                raise ValueError("relative placeholder has no previous argument")
            position = previous
        elif match["index"]:
            position = int(match["index"])
        else:
            position = implicit
            implicit += 1
        previous = position
        # Date/time suffix case matters, unlike %s versus %S.
        if len(conversion) == 2:
            conversion = "t" + match["conversion"][1]
        arguments[position, conversion] += 1
    return arguments


def resources(directory, errors):
    result = {}
    for path in sorted(directory.glob("*.xml")):
        try:
            root = ET.parse(path).getroot()
            if root.tag != "resources":
                raise ValueError("expected a <resources> root")
        except (ET.ParseError, OSError, ValueError) as error:
            errors.append(f"{path}: {error}")
            continue
        for element in root:
            if element.tag not in {"string", "plurals"}:
                continue
            name = element.get("name")
            if not name or name in result:
                errors.append(f"{path}: missing or duplicate key {name!r}")
                continue
            result[name] = element, path
            if element.tag == "plurals":
                quantities = [item.get("quantity") for item in element]
                if ("other" not in quantities or len(set(quantities)) != len(quantities)
                        or not set(quantities) <= QUANTITIES
                        or any(item.tag != "item" for item in element)):
                    errors.append(f"{path}: {name} has invalid plural quantities or no 'other'")
    return result


def formats(element):
    if element.tag == "string":
        return {"": signature(element)}
    if element.get("formatted") == "false":
        return {item.get("quantity"): Counter() for item in element}
    return {item.get("quantity"): signature(item) for item in element}


def check(root):
    errors = []
    default_dir = root / "values"
    if not default_dir.is_dir():
        return [f"{default_dir}: missing default resources"]
    base = resources(default_dir, errors)
    for locale, filenames in REQUIRED_FILES.items():
        for filename in filenames:
            if not (root / locale / filename).is_file():
                errors.append(f"{locale}: missing required translation file {filename}")
    locale_config = root / "xml" / "app_locales.xml"
    complete_dirs = set()
    if locale_config.is_file():
        try:
            advertised = {entry.get(ANDROID_NAME) for entry in ET.parse(locale_config).getroot()}
            for tag, folder in COMPLETE_LOCALES.items():
                if tag in advertised:
                    complete_dirs.add(folder)
                    if not (root / folder).is_dir():
                        errors.append(f"{folder}: missing advertised translation")
        except (ET.ParseError, OSError) as error:
            errors.append(f"{locale_config}: {error}")
    for directory in sorted(root.glob("values-*")):
        if not directory.is_dir() or not LOCALE.match(directory.name) or directory.name.split("-")[1] == "car":
            continue
        translated = resources(directory, errors)
        required = REQUIRED_FILES.get(directory.name, set())
        for name, (original, path) in base.items():
            if ((path.name in required or directory.name in complete_dirs)
                    and original.get("translatable") != "false"
                    and name not in translated):
                errors.append(f"{directory.name}: missing {name}")
        for name, (entry, path) in translated.items():
            if name not in base:
                errors.append(f"{path}: {name} has no default resource")
                continue
            default = base[name][0]
            if default.tag != entry.tag or default.get("translatable") == "false":
                errors.append(f"{path}: {name} has the wrong type or is not translatable")
                continue
            try:
                baseline = formats(default)
                for quantity, arguments in formats(entry).items():
                    expected = baseline.get(quantity, baseline.get("other"))
                    if arguments != expected:
                        errors.append(f"{path}: {name}/{quantity or 'string'} placeholder mismatch")
            except ValueError as error:
                errors.append(f"{path}: {name}: {error}")
    return errors


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("resources", type=Path, nargs="?", default=Path("res"))
    errors = check(parser.parse_args().resources)
    if errors:
        print("\n".join(errors), file=sys.stderr)
        return 1
    print("Android localization checks passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
