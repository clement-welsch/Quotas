package fr.widget.quotas;

enum AgentProvider {
    CODEX(R.string.provider_codex, R.drawable.provider_codex, R.string.account_chatgpt, R.string.no_codex_windows),
    COPILOT(R.string.copilot_name, R.drawable.provider_copilot, R.string.copilot_name, R.string.source_unavailable);

    final int name;
    final int icon;
    final int accountName;
    final int emptySource;

    AgentProvider(int name, int icon, int accountName, int emptySource) {
        this.name = name;
        this.icon = icon;
        this.accountName = accountName;
        this.emptySource = emptySource;
    }
}
