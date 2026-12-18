package fr.widget.quotas;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class QuotaHistoryCsvTest {
    public static void main(String[] args) {
        long at = 1700000000000L;
        long next = at + 60000L;
        long reset = at + 3600000L;
        QuotaHistory.Sample a = new QuotaHistory.Sample(at, QuotaHistory.Point.of(at, reset, 0), null);
        QuotaHistory.Sample b = new QuotaHistory.Sample(next, null,
                QuotaHistory.Point.of(next, reset + 3600000L, 72));
        QuotaHistory.Sample gap = new QuotaHistory.Sample(next + 60000L, null, null);
        List<QuotaHistory.Sample> rows = Arrays.asList(a, b, gap);
        String[] csv = QuotaHistoryCsv.encode(rows).split("\\r\\n");
        check(csv.length == 4, "one row per actual observation");
        check(csv[0].equals("\uFEFFreleve_utc;restant_5h_pct;reset_5h_utc;restant_hebdo_pct;reset_hebdo_utc"),
                "stable spreadsheet header");
        check(csv[1].equals("2023-11-14T22:13:20Z;0;2023-11-14T23:13:20Z;;"),
                "true zero and missing weekly");
        check(csv[2].equals("2023-11-14T22:14:20Z;;;72;2023-11-15T00:13:20Z"),
                "missing 5 h and UTC reset");
        check(csv[3].equals("2023-11-14T22:15:20Z;;;;"), "preserve a gap");
        check(QuotaHistoryCsv.hasValues(rows), "observations available");
        check(!QuotaHistoryCsv.hasValues(Collections.singletonList(gap)), "all gaps");
        check(!QuotaHistoryCsv.hasValues(Collections.emptyList()), "no observations");
        check(QuotaHistory.recent(rows, next, QuotaHistory.RANGE).size() == 2,
                "exclude observations after the export timestamp");
        check(QuotaHistory.recent(rows, next + QuotaHistory.RANGE, QuotaHistory.RANGE).size() == 2,
                "exclude older observations");
        System.out.println("10 quota CSV checks passed");
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
}
