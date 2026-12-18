package fr.widget.quotas;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

final class CodexQuotaParser implements QuotaDecoder {
    static final CodexQuotaParser INSTANCE = new CodexQuotaParser();
    private CodexQuotaParser() {}

    static JSONObject codexLimit(JSONObject data) {
        JSONObject multiple = data.optJSONObject("rateLimitsByLimitId");
        JSONObject entry = multiple == null ? null : multiple.optJSONObject("codex");
        if (entry == null) {
            JSONObject single = data.optJSONObject("rateLimits");
            if (single != null && "codex".equals(single.optString("limitId", "codex"))) entry = single;
        }
        return entry;
    }

    @Override public List<QuotaMetric> read(JSONObject data) {
        JSONObject entry = codexLimit(data);
        if (entry == null) return Collections.emptyList();
        List<QuotaMetric> metrics = new ArrayList<>(2);
        for (String field : new String[]{"primary", "secondary"}) {
            JSONObject value = entry.optJSONObject(field);
            if (value == null) continue;
            int minutes = value.optInt("windowDurationMins");
            double used = value.optDouble("usedPercent");
            if (minutes <= 0) continue;
            if (value.isNull("usedPercent") || (Double.isFinite(used) && used >= 0 && used <= 100)) {
                metrics.add(new QuotaMetric(field, minutes, value.isNull("usedPercent") ? Double.NaN : used,
                        null, QuotaMetric.Unit.PERCENT, QuotaMetric.Direction.USED,
                        TimeUnit.SECONDS.toMillis(value.optLong("resetsAt"))));
            }
        }
        metrics.sort(Comparator.comparingInt(metric -> metric.windowMinutes));
        return Collections.unmodifiableList(metrics);
    }
}
