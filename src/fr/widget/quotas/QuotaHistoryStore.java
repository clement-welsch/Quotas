package fr.widget.quotas;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class QuotaHistoryStore {
    static final String KEY = "codexHistoryV1";

    private QuotaHistoryStore() {}

    static List<QuotaHistory.Sample> load(String previous, long now) {
        return load(previous, now, QuotaHistory.RANGE);
    }

    static List<QuotaHistory.Sample> load(String previous, long now, long range) {
        return QuotaHistory.recent(decode(previous), now, range);
    }

    /** Called with the account writer's snapshot; the caller commits this with the cache. */
    static String record(String previous, List<QuotaMetric> windows, long now) throws JSONException {
        return encode(QuotaHistory.append(decode(previous), QuotaHistory.capture(windows, now)));
    }

    static List<QuotaHistory.Sample> decode(String value) {
        try {
            JSONArray rows = new JSONArray(value);
            List<QuotaHistory.Sample> samples = new ArrayList<>();
            for (int i = Math.max(0, rows.length() - QuotaHistory.MAX_SAMPLES); i < rows.length(); i++) {
                JSONArray row = rows.optJSONArray(i);
                if (row == null) continue;
                long observed = row.optLong(0, 0);
                if (observed <= 0) continue;
                samples.add(new QuotaHistory.Sample(observed, point(row.optJSONArray(1), observed),
                        point(row.optJSONArray(2), observed)));
            }
            return samples;
        } catch (JSONException e) {
            return Collections.emptyList();
        }
    }

    static String encode(List<QuotaHistory.Sample> samples) throws JSONException {
        JSONArray rows = new JSONArray();
        for (QuotaHistory.Sample sample : samples) {
            rows.put(new JSONArray().put(sample.observed).put(pack(sample.five)).put(pack(sample.week)));
        }
        return rows.toString();
    }

    private static QuotaHistory.Point point(JSONArray values, long observed) {
        if (values == null) return null;
        return QuotaHistory.Point.of(observed, values.optLong(0, 0), values.optInt(1, -1));
    }

    private static Object pack(QuotaHistory.Point point) throws JSONException {
        return point == null ? org.json.JSONObject.NULL
                : new JSONArray().put(point.reset).put(point.remaining);
    }
}
