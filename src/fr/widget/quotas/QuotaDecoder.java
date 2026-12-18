package fr.widget.quotas;

import org.json.JSONObject;

import java.util.List;

interface QuotaDecoder {
    List<QuotaMetric> read(JSONObject response);
}
