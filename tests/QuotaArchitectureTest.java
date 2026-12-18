package fr.widget.quotas;

import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class QuotaArchitectureTest {
    private static final long RESET = Instant.parse("2027-01-19T15:00:00Z").toEpochMilli();
    private static int cases;

    private static void check(boolean value, String test) {
        if (!value) throw new AssertionError(test);
        cases++;
    }

    private static JSONObject window(int duration, Object used) {
        return new JSONObject().put("windowDurationMins", duration)
                .put("usedPercent", used).put("resetsAt", RESET / 1000);
    }

    private static JSONObject codex(JSONObject entry) {
        return new JSONObject().put("rateLimitsByLimitId", new JSONObject().put("codex", entry));
    }

    private static QuotaSnapshot snapshot(List<QuotaMetric> metrics, QuotaSnapshot.Compact compact) {
        return new QuotaSnapshot(metrics, QuotaSnapshot.State.READY, RESET - 60000, compact);
    }

    public static void main(String[] args) throws Exception {
        QuotaDecoder codex = CodexQuotaParser.INSTANCE;
        JSONObject published = new JSONObject().put("primary", window(10080, 71))
                .put("secondary", window(300, 99.9));
        List<QuotaMetric> live = codex.read(codex(published));
        check(live.size() == 2, "Codex has two metrics");
        check(QuotaSnapshot.FailureReason.persisted(null) == QuotaSnapshot.FailureReason.UNKNOWN,
                "legacy failure prefs are generic");
        check(QuotaSnapshot.FailureReason.persisted("newer_reason") == QuotaSnapshot.FailureReason.UNKNOWN,
                "unrecognized reason falls back to generic");
        check(QuotaSnapshot.FailureReason.persisted("OFFLINE") == QuotaSnapshot.FailureReason.OFFLINE,
                "offline prefs round trip");
        check(QuotaSnapshot.FailureReason.persisted("TIMED_OUT") == QuotaSnapshot.FailureReason.TIMED_OUT,
                "timeout prefs round trip");
        check(QuotaSnapshot.FailureReason.fromException(new java.net.SocketTimeoutException())
                == QuotaSnapshot.FailureReason.TIMED_OUT, "timeout is distinct from offline");
        check(QuotaSnapshot.FailureReason.fromException(new java.io.IOException())
                == QuotaSnapshot.FailureReason.UNKNOWN, "other IO failures are not assumed offline");
        QuotaSnapshot offline = CodexSession.snapshot(live, true, false, false, true, RESET - 1000,
                QuotaSnapshot.FailureReason.OFFLINE);
        check(offline.state == QuotaSnapshot.State.FAILED && offline.observedAt == RESET - 1000
                && offline.rows(false).size() == 2
                && offline.failureReason == QuotaSnapshot.FailureReason.OFFLINE, "offline retains reading and time");
        QuotaSnapshot reconnect = CodexSession.snapshot(live, true, true, false, true, RESET - 1000,
                QuotaSnapshot.FailureReason.TIMED_OUT);
        check(reconnect.state == QuotaSnapshot.State.RECONNECT_REQUIRED && reconnect.rows(false).isEmpty()
                && reconnect.failureReason == QuotaSnapshot.FailureReason.UNKNOWN,
                "confirmed auth rejection remains separate and takes precedence");
        check(live.get(0).windowMinutes == 300 && live.get(1).windowMinutes == 10080, "same order");
        check(live.get(0).remainingPercent() == 1, "same near-zero floor");
        check(live.get(1).remainingPercent() == 29, "no floating-point regression");
        check(live.get(0).resetMillis == RESET, "seconds converted to millis");
        check(codex.read(new JSONObject().put("rateLimits", published)).get(1).remainingPercent() == 29,
                "reads the preserved on-device cache");
        check(codex.read(new JSONObject().put("rateLimits", new JSONObject(published.toString())
                .put("limitId", "other"))).isEmpty(), "ignore other Codex limit buckets");
        check(codex.read(codex(new JSONObject().put("primary", window(0, 20)))).isEmpty(),
                "invalid duration ignored");
        check(codex.read(codex(new JSONObject().put("primary", window(300, 101)))).isEmpty(),
                "invalid Codex percentage ignored");
        check(codex.read(codex(new JSONObject().put("primary", window(300, JSONObject.NULL))))
                .get(0).remainingPercent() == null, "null Codex percentage unknown");
        check(codex.read(codex(new JSONObject().put("primary", window(300, 100))))
                .get(0).remainingPercent() == 0, "Codex exhausted");
        check(snapshot(live, QuotaSnapshot.Compact.IN_ORDER).rows(true).size() == 2,
                "compact Codex keeps both windows");
        check(snapshot(live, QuotaSnapshot.Compact.IN_ORDER).rows(false).size() == 2, "large Codex stays at two");

        QuotaDecoder openCode = new OpenCodeGoFixtureDecoder();
        JSONObject fixture = new JSONObject(new String(Files.readAllBytes(Paths.get(args[0])),
                StandardCharsets.UTF_8));
        List<QuotaMetric> go = openCode.read(fixture);
        check(go.size() == 3 && go.get(2).id.equals("monthly"), "OpenCode three independent windows");
        check(go.get(0).remainingPercent() == 65 && go.get(1).remainingPercent() == 0, "used to remaining");
        check(go.get(0).resetMillis == RESET, "ISO instant converted");
        QuotaSnapshot goSnapshot = snapshot(go, QuotaSnapshot.Compact.TIGHTEST_FIRST);
        check(goSnapshot.rows(false).size() == 3, "large selects all OpenCode windows");
        check(goSnapshot.rows(true).size() == 1 && goSnapshot.rows(true).get(0).id.equals("weekly"),
                "compact highlights the tightest known window");
        check(!goSnapshot.stale(RESET - 1) && goSnapshot.stale(RESET), "passed reset makes data stale");
        check(openCode.read(new JSONObject().put("error", "not entitled")).isEmpty(),
                "error cannot look like empty usage");
        JSONObject mixed = new JSONObject().put("usage", new JSONObject()
                .put("rolling", new JSONObject().put("percent", 101).put("resetsAt", "2027-01-19T15:00:00Z"))
                .put("monthly", new JSONObject().put("percent", 12).put("resetsAt", "bad")));
        List<QuotaMetric> partial = openCode.read(mixed);
        check(partial.size() == 2 && partial.get(0).remainingPercent() == null, "invalid usage stays unknown");
        check(!partial.get(1).hasResetTime() && partial.get(1).remainingPercent() == 88, "unknown reset preserved");
        check(snapshot(partial, QuotaSnapshot.Compact.TIGHTEST_FIRST).rows(true).get(0).id.equals("monthly"),
                "unknown cannot beat known quota");

        QuotaMetric amountOnly = new QuotaMetric("monthly", 0, 42, null, QuotaMetric.Unit.CREDITS,
                QuotaMetric.Direction.USED, 0);
        check(amountOnly.hasAmount() && amountOnly.remainingPercent() == null,
                "do not invent credit allocation or percentage");
        QuotaMetric withLimit = new QuotaMetric("monthly", 0, 60, 100.0, QuotaMetric.Unit.CREDITS,
                QuotaMetric.Direction.USED, 0);
        check(withLimit.remainingPercent() == 40, "known allocation can yield a meter");
        check(snapshot(Collections.emptyList(), QuotaSnapshot.Compact.TIGHTEST_FIRST).rows(true).isEmpty(),
                "no placeholders as zero values");
        List<QuotaMetric> original = new ArrayList<>(go);
        QuotaSnapshot immutable = snapshot(original, QuotaSnapshot.Compact.IN_ORDER);
        original.clear();
        check(immutable.rows(false).size() == 3, "snapshot isolates source mutation");
        System.out.println(cases + " quota architecture tests passed");
    }
}
