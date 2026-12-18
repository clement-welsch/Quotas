"""Check the pinned supplemental notices, optionally as shipped in an APK/AAB."""
import hashlib
import io
import json
from pathlib import Path
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
BUNDLE = "Codex-THIRD-PARTY-NOTICES.zip"
INDEX = "Codex-THIRD-PARTY-INDEX.txt"
EXPECTED = "1d319da1948424d078b7cbf67e2b1f480a605a142d3da0c784fefb3f73c5021c"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def verify_bundle(payload, index):
    require(hashlib.sha256(payload).hexdigest() == EXPECTED, "notice archive checksum mismatch")
    with zipfile.ZipFile(io.BytesIO(payload)) as archive:
        manifest = json.loads(archive.read("manifest.json"))
        registry = {f"{i['name']}-{i['version']}": i for i in manifest["registry"]}
        require(registry and all(component["texts"] for component in registry.values()),
                "missing recovered registry notices")
        for name in ("ring-0.17.14", "icu_collections-2.2.0", "icu_normalizer-2.2.0"):
            require(registry[name]["texts"], f"missing notice: {name}")
        for name in ("OpenSSL 3.6.4", "AWS-LC 5.7.0", "musl libc",
                     "Rust standard library 1.99.1", "SQLite 3.54.1"):
            require(manifest["native"][name]["texts"], f"missing notice: {name}")
        covered = [i for i in registry.values() if i.get("spdx") == "MPL-2.0"]
        require(len(covered) == 8, "unexpected MPL component set")
        for component in covered:
            require(component["texts"] and component["source"].encode() in index,
                    f"missing MPL license text or source link: {component['name']}")
        for component in [*registry.values(), *manifest["native"].values()]:
            for path in component["texts"].values():
                actual = hashlib.sha256(archive.read(path)).hexdigest()
                require(path == f"texts/{actual}.txt", f"incorrect notice digest: {path}")


def main():
    directory = ROOT / "third_party" / "codex"
    payload, index = (directory / BUNDLE).read_bytes(), (directory / INDEX).read_bytes()
    verify_bundle(payload, index)
    for argument in sys.argv[1:]:
        path = Path(argument)
        prefix = "base/assets/" if path.suffix.lower() == ".aab" else "assets/"
        with zipfile.ZipFile(path) as artifact:
            require(artifact.read(prefix + BUNDLE) == payload, "wrong bundled notices")
            require(artifact.read(prefix + INDEX) == index, "wrong bundled notice index")
    print("Codex supplemental notices verified")


if __name__ == "__main__":
    try:
        main()
    except (OSError, KeyError, ValueError, zipfile.BadZipFile) as error:
        sys.exit(f"Codex notices: {error}")
