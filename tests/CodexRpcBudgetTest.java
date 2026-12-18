package fr.widget.quotas;

import java.net.SocketTimeoutException;
import java.util.concurrent.TimeUnit;

public final class CodexRpcBudgetTest {
    private static long seconds(long value) {
        return TimeUnit.SECONDS.toNanos(value);
    }

    public static void main(String[] args) throws Exception {
        // Use a near-wrap start value: subtraction must also work across nanoTime rollover.
        long[] now = {Long.MAX_VALUE - seconds(20)};
        CodexRpcBudget budget = new CodexRpcBudget(() -> now[0]);
        equal(budget.limitWaitNanos(seconds(40)), seconds(40), "initialization keeps its 40-second cap");
        now[0] += seconds(25);
        equal(budget.limitWaitNanos(seconds(40)), seconds(35), "account check shares the budget");
        now[0] += seconds(10);
        equal(budget.limitWaitNanos(seconds(12)), seconds(12), "per-request cap still applies");
        equal(budget.remainingNanos(), seconds(25), "first usage shares previous waits");
        now[0] += seconds(24);
        equal(budget.limitWaitNanos(seconds(40)), seconds(1), "retry gets only the remaining time");
        now[0] += seconds(1);
        timeout(() -> budget.limitWaitNanos(seconds(40)), "expired retry cannot poll even a queued result");
        timeout(budget::remainingNanos, "expired retry cannot send another request");
        CodexRpcBudget next = new CodexRpcBudget(() -> now[0]);
        timeout(() -> next.limitWaitNanos(0), "an individual RPC can still time out first");
        System.out.println("Codex quota refresh budget checks passed");
    }

    private static void equal(long actual, long expected, String message) {
        if (actual != expected) throw new AssertionError(message);
    }

    private static void timeout(Probe probe, String message) throws Exception {
        try {
            probe.run();
            throw new AssertionError(message);
        } catch (SocketTimeoutException expected) {
            // The refresh job treats transport timeout as an ordinary failure, not an auth rejection.
        }
    }

    private interface Probe {
        long run() throws SocketTimeoutException;
    }
}
