package fr.widget.quotas;

import java.net.SocketTimeoutException;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** One monotonic deadline for a manually requested quota read, including recovery. */
final class CodexRpcBudget {
    private static final long MANUAL_BUDGET_NANOS = TimeUnit.SECONDS.toNanos(60);
    private final LongSupplier nanoTime;
    private final long deadline;

    static CodexRpcBudget manualRefresh() {
        return new CodexRpcBudget(System::nanoTime);
    }

    CodexRpcBudget(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
        this.deadline = nanoTime.getAsLong() + MANUAL_BUDGET_NANOS;
    }

    long remainingNanos() throws SocketTimeoutException {
        long remaining = deadline - nanoTime.getAsLong();
        if (remaining <= 0) throw timeout();
        return remaining;
    }

    long limitWaitNanos(long requestRemaining) throws SocketTimeoutException {
        long available = Math.min(requestRemaining, remainingNanos());
        if (available <= 0) throw timeout();
        return available;
    }

    private static SocketTimeoutException timeout() {
        return new SocketTimeoutException("Codex quota refresh timed out");
    }
}
