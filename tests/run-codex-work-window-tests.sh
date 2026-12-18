#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
if [[ -n ${ECJ_JAR:-} ]]; then
    compiler=(java -jar "$ECJ_JAR" -proc:none -8)
else
    compiler=(javac --release 8)
fi
src="$root/src/fr/widget/quotas"
"${compiler[@]}" -encoding UTF-8 -d "$out" \
    "$src/QuotaMetric.java" "$src/QuotaSnapshot.java" "$src/QuotaTiming.java" "$src/CodexWorkWindow.java" \
    "$root/tests/CodexWorkWindowTest.java"
java -cp "$out" fr.widget.quotas.CodexWorkWindowTest
