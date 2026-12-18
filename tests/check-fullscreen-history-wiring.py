"""Pin the Android integration contract not exercised by the pure chart tests."""
import pathlib
import re

root = pathlib.Path(__file__).resolve().parents[1]
src = root / "src/fr/widget/quotas"
fullscreen = (src / "CodexDashboardActivity.java").read_text(encoding="utf-8")
history = (src / "QuotaHistoryActivity.java").read_text(encoding="utf-8")

for screen in (fullscreen, history):
    assert re.search(r"QuotaState\.history\s*\(", screen), "Read only the verified account's history"
    assert re.search(r"QuotaState\.HISTORY_UPDATED\.equals\(key\)", screen), "Observe the archive's revision"
    assert "QuotaHistoryStore.KEY" not in screen, "Never fall back to removed plaintext storage"
assert re.search(r"QuotaState\.history\(this,\s*now,\s*QuotaHistory\.RANGE\)", fullscreen), "Preserve the 24-hour chart"
print("Both Android history screens use the verified archive and observe updates.")
