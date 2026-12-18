#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
python3 "$root/tests/check-fullscreen-history-wiring.py"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
if [[ -n ${ECJ_JAR:-} ]]; then
    compiler=(java -jar "$ECJ_JAR" -proc:none -8)
else
    compiler=(javac --release 8)
fi
src="$root/src/fr/widget/quotas"
"${compiler[@]}" -encoding UTF-8 -d "$out" \
    "$src/QuotaMetric.java" "$src/QuotaSnapshot.java" "$src/QuotaTiming.java" "$src/QuotaTone.java" "$src/HistoryCurrentReading.java" \
    "$src/QuotaHistory.java" "$src/CodexDashboard.java" \
    "$root/tests/HistoryCurrentReadingTest.java" "$root/tests/CodexDashboardTest.java" "$root/tests/QuotaTimingTest.java"
java -cp "$out" fr.widget.quotas.HistoryCurrentReadingTest
java -cp "$out" fr.widget.quotas.CodexDashboardTest
java -cp "$out" fr.widget.quotas.QuotaTimingTest
