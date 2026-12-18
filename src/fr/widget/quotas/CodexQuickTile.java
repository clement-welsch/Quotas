package fr.widget.quotas;

import android.app.AlertDialog;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.view.WindowManager;

public final class CodexQuickTile extends TileService {
    private AlertDialog preview;

    @Override public void onStartListening() {
        super.onStartListening();
        Tile tile = getQsTile();
        if (tile != null) {
            // Fixed label: System UI keeps no usage figures, including on the lock screen.
            tile.setLabel(getString(R.string.codex_quick_title));
            tile.setState(Tile.STATE_INACTIVE);
            tile.updateTile();
        }
    }

    @Override public void onClick() {
        super.onClick();
        if (isLocked()) {
            unlockAndRun(this::showReading);
        } else {
            showReading();
        }
    }

    private void showReading() {
        if (isLocked() || (preview != null && preview.isShowing())) return;
        long now = System.currentTimeMillis();
        QuotaState state = QuotaState.load(this);
        CodexQuickReading reading = CodexQuickReading.from(state.snapshot(false), now);
        String message;
        switch (reading.status) {
            case DISCONNECTED:
                message = getString(state.reconnectRequired ? R.string.codex_reconnect_required
                        : R.string.codex_quick_disconnected);
                break;
            case NO_READING:
                message = getString(R.string.codex_quick_no_reading);
                break;
            default:
                String date = QuotaLabels.observedAt(this, reading.observedAt, now, false);
                int status = reading.status == CodexQuickReading.Status.CACHED
                        ? R.string.codex_quick_cached : R.string.codex_quick_observed;
                message = getString(R.string.codex_quick_values,
                        amount(reading.fiveHourPercent), amount(reading.weeklyPercent))
                        + "\n\n" + getString(status, date);
        }
        preview = new AlertDialog.Builder(this)
                .setTitle(R.string.codex_quick_title)
                .setMessage(message)
                .setPositiveButton(R.string.widget_dialog_ok, null)
                .create();
        if (preview.getWindow() != null) {
            preview.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
        showDialog(preview);
    }

    private String amount(Integer value) {
        return value == null ? getString(R.string.dash)
                : getString(R.string.codex_quick_percent, value);
    }

    @Override public void onDestroy() {
        if (preview != null) preview.dismiss();
        super.onDestroy();
    }
}
