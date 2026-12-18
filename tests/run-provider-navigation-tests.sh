#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
if [[ -n ${ECJ_JAR:-} ]]; then
    compiler=(java -jar "$ECJ_JAR" -proc:none -17)
else
    compiler=(javac --release 17)
fi
"${compiler[@]}" -encoding UTF-8 -d "$out" \
    "$root/src/fr/widget/quotas/ProviderNavigation.java" "$root/tests/ProviderNavigationTest.java"
java -cp "$out" fr.widget.quotas.ProviderNavigationTest
