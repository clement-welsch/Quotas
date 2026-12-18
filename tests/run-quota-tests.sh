#!/usr/bin/env bash
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
: "${JSON_JAR:?Path to org.json:json JAR for JVM tests}"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
pkg="$root/src/fr/widget/quotas"
if [[ -n ${ECJ_JAR:-} ]]; then
    compiler=(java -jar "$ECJ_JAR" -proc:none -17)
else
    compiler=(javac --release 17)
fi
"${compiler[@]}" -encoding UTF-8 -cp "$JSON_JAR" -d "$out" \
    "$pkg/CodexHistoryEncryption.java" "$root/tests/CodexHistoryEncryptionTest.java" \
    "$pkg/QuotaTiming.java" "$pkg/QuotaMetric.java" "$pkg/QuotaSnapshot.java" \
    "$pkg/CodexQuickReading.java" "$root/tests/CodexQuickReadingTest.java" \
    "$pkg/QuotaDecoder.java" "$pkg/CodexQuotaParser.java" "$pkg/CodexSession.java" \
    "$root/tests/OpenCodeGoFixtureDecoder.java" "$root/tests/QuotaArchitectureTest.java" \
    "$root/tests/QuotaTimingTest.java" "$root/tests/CodexSessionTest.java" \
    "$pkg/WhatsNewPolicy.java" "$root/tests/WhatsNewPolicyTest.java" \
    "$pkg/CodexRpcBudget.java" "$root/tests/CodexRpcBudgetTest.java" \
    "$pkg/RefreshCompletion.java" "$root/tests/RefreshCompletionTest.java" \
    "$pkg/RefreshDispatch.java" "$root/tests/RefreshDispatchTest.java"
java -cp "$out:$JSON_JAR" fr.widget.quotas.QuotaTimingTest
java -cp "$out:$JSON_JAR" fr.widget.quotas.QuotaArchitectureTest "$root/tests/fixtures/opencode-go-usage.json"
java -cp "$out:$JSON_JAR" fr.widget.quotas.CodexQuickReadingTest
java -cp "$out:$JSON_JAR" fr.widget.quotas.CodexSessionTest
java -cp "$out:$JSON_JAR" fr.widget.quotas.WhatsNewPolicyTest
java -cp "$out:$JSON_JAR" fr.widget.quotas.CodexRpcBudgetTest
java -cp "$out:$JSON_JAR" fr.widget.quotas.RefreshCompletionTest
java -cp "$out:$JSON_JAR" fr.widget.quotas.RefreshDispatchTest
java -cp "$out:$JSON_JAR" fr.widget.quotas.CodexHistoryEncryptionTest
