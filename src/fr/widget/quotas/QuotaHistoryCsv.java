package fr.widget.quotas;

import java.time.Instant;
import java.util.List;

final class QuotaHistoryCsv {
    private static final String HEADER =
            "releve_utc;restant_5h_pct;reset_5h_utc;restant_hebdo_pct;reset_hebdo_utc\r\n";

    private QuotaHistoryCsv() {}

    static boolean hasValues(List<QuotaHistory.Sample> samples) {
        for (QuotaHistory.Sample sample : samples) {
            if (sample.five != null || sample.week != null) return true;
        }
        return false;
    }

    static String encode(List<QuotaHistory.Sample> samples) {
        // BOM for spreadsheet readers that otherwise guess a legacy character set.
        StringBuilder csv = new StringBuilder("\uFEFF").append(HEADER);
        for (QuotaHistory.Sample sample : samples) {
            csv.append(Instant.ofEpochMilli(sample.observed));
            append(csv, sample.five);
            append(csv, sample.week);
            csv.append("\r\n");
        }
        return csv.toString();
    }

    private static void append(StringBuilder csv, QuotaHistory.Point point) {
        csv.append(';');
        if (point != null) csv.append(point.remaining);
        csv.append(';');
        if (point != null) csv.append(Instant.ofEpochMilli(point.reset));
    }
}
