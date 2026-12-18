package fr.widget.quotas;

import java.util.ArrayList;
import java.util.List;

public final class RefreshDispatchTest {
    public static void main(String[] args) {
        check(true, false, false, true, true, true, RefreshDispatch.Result.IN_PROGRESS, List.of());
        check(false, true, false, true, true, true, RefreshDispatch.Result.AUTOMATIC_PENDING, List.of());
        check(false, true, true, true, true, true, RefreshDispatch.Result.MANUAL_PENDING, List.of());
        check(false, false, false, true, true, true, RefreshDispatch.Result.ACCEPTED, List.of(true));
        check(false, false, false, true, false, true, RefreshDispatch.Result.ACCEPTED, List.of(true, false));
        check(false, false, false, true, false, false, RefreshDispatch.Result.REJECTED, List.of(true, false));
        check(false, false, false, false, false, false, RefreshDispatch.Result.REJECTED, List.of(false));
        check(false, false, false, false, false, true, RefreshDispatch.Result.ACCEPTED, List.of(false));
    }

    private static void check(boolean running, boolean pending, boolean manual, boolean expedite,
                              boolean fastOk, boolean regularOk, RefreshDispatch.Result expected,
                              List<Boolean> calls) {
        List<Boolean> actualCalls = new ArrayList<>();
        RefreshDispatch.Result actual = RefreshDispatch.request(running, pending, manual, expedite, fast -> {
            actualCalls.add(fast);
            return fast ? fastOk : regularOk;
        });
        if (actual != expected || !calls.equals(actualCalls)) {
            throw new AssertionError("Expected " + expected + " " + calls + ", got " + actual + " " + actualCalls);
        }
    }
}
