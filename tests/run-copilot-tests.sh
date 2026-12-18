#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
: "${JSON_JAR:?Path to org.json:json JAR for JVM tests}"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
if [[ -n ${ECJ_JAR:-} ]]; then
    compiler=(java -jar "$ECJ_JAR" -proc:none -17)
else
    compiler=(javac --release 17)
fi
"${compiler[@]}" -encoding UTF-8 -cp "$JSON_JAR" -d "$out" \
    "$root/src/fr/widget/quotas/CopilotUsage.java" "$root/tests/CopilotUsageTest.java"
java -cp "$out:$JSON_JAR" fr.widget.quotas.CopilotUsageTest
