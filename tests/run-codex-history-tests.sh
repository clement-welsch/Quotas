#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
: "${JSON_JAR:?Path to org.json:json JAR for JVM tests}"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
if [[ -n ${ECJ_JAR:-} ]]; then
    compiler=(java -jar "$ECJ_JAR" -proc:none -8)
else
    compiler=(javac --release 8)
fi
src="$root/src/fr/widget/quotas"
"${compiler[@]}" -encoding UTF-8 -cp "$JSON_JAR" -d "$out" \
    "$src/HistoryViewport.java" "$src/QuotaMetric.java" "$src/QuotaHistory.java" "$src/QuotaHistoryStore.java" "$src/HistoryChartCursor.java" "$src/QuotaHistoryHour.java" "$src/QuotaHistoryCsv.java" \
    "$root/tests/HistoryViewportTest.java" "$root/tests/QuotaHistoryTest.java" "$root/tests/HistoryChartCursorTest.java" "$root/tests/QuotaZeroPlateauTest.java" "$root/tests/QuotaHistoryHourTest.java" "$root/tests/QuotaHistoryCsvTest.java"
java -cp "$out:$JSON_JAR" fr.widget.quotas.QuotaHistoryTest
java -cp "$out:$JSON_JAR" fr.widget.quotas.HistoryChartCursorTest
java -cp "$out:$JSON_JAR" fr.widget.quotas.QuotaZeroPlateauTest
java -cp "$out:$JSON_JAR" fr.widget.quotas.QuotaHistoryHourTest
java -cp "$out:$JSON_JAR" fr.widget.quotas.QuotaHistoryCsvTest
java -cp "$out:$JSON_JAR" fr.widget.quotas.HistoryViewportTest
