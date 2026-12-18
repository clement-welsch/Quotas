package fr.widget.quotas;

import java.util.Collections;

final class QuotaCards {
    private QuotaCards() {}

    static QuotaSnapshot forProvider(AgentProvider provider, QuotaState codex, boolean refreshing) {
        if (provider == AgentProvider.CODEX) return codex.snapshot(refreshing);
        return new QuotaSnapshot(Collections.emptyList(), QuotaSnapshot.State.UNAVAILABLE,
                0, QuotaSnapshot.Compact.IN_ORDER);
    }
}
