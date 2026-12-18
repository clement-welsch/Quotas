package fr.widget.quotas;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.time.YearMonth;

public final class CopilotUsageTest {
    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);
    private static int checks;

    public static void main(String[] args) throws Exception {
        equal(125.25, decode(rows(credit("Copilot AI Credits", "ai-credits", 100.25, 0),
                credit("Copilot", "credits", 25, 2), credit("Actions", "minutes", 999, 999))));
        equal(null, decode(rows()));
        equal(null, decode(rows(credit("Actions", "minutes", 100, 100))));
        equal(0.0, decode(rows(credit("Copilot AI Credits", "ai-credits", 0, 0))));
        equal(0.3, decode(rows(credit("Copilot", "credits", 0.1, 0), credit("Copilot", "credits", 0.2, 0))));
        invalid(rows(credit("Copilot", "requests", 3, 0)));
        invalid(rows(credit("Copilot", "credits", -3, 0)));
        invalid(rows(credit("Copilot", "credits", "3", 0)));
        invalid(rows(credit("Copilot", "credits", 3, 0).put("grossQuantity", JSONObject.NULL)));
        invalid(rows().put("user", "someone-else"));
        invalid(rows().put("timePeriod", new JSONObject().put("year", 2026).put("month", 11)));
        invalid(rows().put("timePeriod", new JSONObject().put("year", 2025).put("month", 12)));
        invalid(rows().put("usageItems", new JSONObject()));
        equal(2.0, decode(rows(credit("copilot ai credits", "AI-CREDITS", 2, 0))
                .put("timePeriod", new JSONObject().put("year", 2026))));
        System.out.println(checks + " Copilot billing tests passed");
    }

    private static Double decode(JSONObject report) throws Exception {
        return CopilotUsage.decode(report, "test-person", DECEMBER);
    }

    private static JSONObject rows(JSONObject... rows) throws Exception {
        JSONArray array = new JSONArray();
        for (JSONObject row : rows) array.put(row);
        return new JSONObject().put("user", "Test-Person").put("usageItems", array)
                .put("timePeriod", new JSONObject().put("year", 2026).put("month", 12));
    }

    private static JSONObject credit(String product, String unit, Object gross, Object net) throws Exception {
        return new JSONObject().put("product", product).put("unitType", unit)
                .put("grossQuantity", gross).put("netQuantity", net);
    }

    private static void equal(Double expected, Double actual) {
        if (!java.util.Objects.equals(expected, actual))
            throw new AssertionError("Expected " + expected + " but got " + actual);
        checks++;
    }

    private static void invalid(JSONObject report) throws Exception {
        try {
            decode(report);
            throw new AssertionError("Invalid report accepted");
        } catch (JSONException expected) { checks++; }
    }
}
