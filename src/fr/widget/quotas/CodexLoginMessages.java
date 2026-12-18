package fr.widget.quotas;

import android.content.Context;

final class CodexLoginMessages {
    private CodexLoginMessages() {}

    static String failure(Context context, String category) {
        final CodexLoginProtocol.Failure failure;
        try {
            failure = CodexLoginProtocol.Failure.valueOf(category);
        } catch (IllegalArgumentException invalid) {
            return context.getString(R.string.login_ui_incomplete);
        }
        return context.getString(failureResource(failure));
    }

    private static int failureResource(CodexLoginProtocol.Failure failure) {
        switch (failure) {
            case UNKNOWN: return R.string.login_ui_failure_unknown;
            case CODE_TIMEOUT: return R.string.login_ui_failure_code_timeout;
            case CANCELLED: return R.string.login_ui_failure_cancelled;
            case ACCOUNT_CHANGED: return R.string.login_ui_failure_account_changed;
            case SESSION_EXCHANGE: return R.string.login_ui_failure_session_exchange;
            case HTTP_STATUS: return R.string.login_ui_failure_http_status;
            case TRANSPORT: return R.string.login_ui_failure_transport;
            case DECODING: return R.string.login_ui_failure_decoding;
            case PERSISTENCE: return R.string.login_ui_failure_persistence;
            case STORAGE: return R.string.login_ui_failure_storage;
            default: throw new AssertionError(failure);
        }
    }
}
