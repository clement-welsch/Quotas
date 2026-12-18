package fr.widget.quotas;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.YearMonth;
import java.time.ZoneOffset;
import java.math.BigDecimal;

final class CopilotUsage {
    private CopilotUsage() {}

    static YearMonth currentMonth() {
        return YearMonth.now(ZoneOffset.UTC);
    }

    // A report may be empty (for example if billing is managed by an organization).
    // Do not turn absence of applicable rows into a confirmed zero.
    static Double decode(JSONObject report, String login, YearMonth month) throws JSONException {
        if (!login.equalsIgnoreCase(report.getString("user"))) throw new JSONException("Account mismatch");
        JSONObject period = report.getJSONObject("timePeriod");
        if (period.getInt("year") != month.getYear()
                || (period.has("month") && period.getInt("month") != month.getMonthValue())) {
            throw new JSONException("Unexpected period");
        }
        JSONArray rows = report.getJSONArray("usageItems");
        BigDecimal total = BigDecimal.ZERO;
        boolean present = false;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String product = row.getString("product");
            if (!"Copilot AI Credits".equalsIgnoreCase(product) && !"Copilot".equalsIgnoreCase(product)) continue;
            String unit = row.getString("unitType");
            if (!"ai-credits".equalsIgnoreCase(unit) && !"credits".equalsIgnoreCase(unit)) {
                throw new JSONException("Unexpected Copilot credit unit");
            }
            Object value = row.get("grossQuantity");
            if (!(value instanceof Number)) throw new JSONException("Invalid gross quantity");
            BigDecimal quantity;
            try {
                quantity = new BigDecimal(value.toString());
            } catch (NumberFormatException e) {
                throw new JSONException("Invalid gross quantity");
            }
            if (quantity.signum() < 0) throw new JSONException("Invalid gross quantity");
            total = total.add(quantity);
            present = true;
        }
        if (!Double.isFinite(total.doubleValue())) throw new JSONException("Invalid total");
        return present ? total.doubleValue() : null;
    }
}
