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
src="$root/src/fr/widget/quotas"
"${compiler[@]}" -encoding UTF-8 -d "$out" \
    "$src/QuotaMetric.java" "$src/QuotaTiming.java" "$src/QuotaThreshold.java" "$root/tests/QuotaThresholdTest.java"
java -cp "$out" fr.widget.quotas.QuotaThresholdTest
