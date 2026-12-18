package fr.widget.quotas;

import org.json.JSONObject;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

final class OpenCodeGoFixtureDecoder implements QuotaDecoder {
    @Override public List<QuotaMetric> read(JSONObject response) {
        List<QuotaMetric> rows = new ArrayList<>();
        JSONObject usage = response.optJSONObject("usage");
        if (usage == null) return rows;
        add(rows, usage.optJSONObject("rolling"), "rolling", 300);
        add(rows, usage.optJSONObject("weekly"), "weekly", 10080);
        add(rows, usage.optJSONObject("monthly"), "monthly", 0);
        return rows;
    }

    private static void add(List<QuotaMetric> rows, JSONObject data, String id, int minutes) {
        if (data == null) return;
        Object raw = data.opt("percent");
        double percent = raw instanceof Number ? ((Number) raw).doubleValue() : Double.NaN;
        if (!Double.isFinite(percent) || percent < 0 || percent > 100) percent = Double.NaN;
        long reset = 0;
        try {
            reset = Math.max(0, Instant.parse(data.optString("resetsAt")).toEpochMilli());
        } catch (DateTimeParseException | ArithmeticException ignored) {
            // An invalid timestamp does not discard a valid percentage.
        }
        if (Double.isFinite(percent) || reset > 0) rows.add(new QuotaMetric(id, minutes, percent,
                null, QuotaMetric.Unit.PERCENT, QuotaMetric.Direction.USED, reset));
    }
}
