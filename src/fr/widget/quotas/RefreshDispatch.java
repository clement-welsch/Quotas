package fr.widget.quotas;

import java.util.function.Predicate;

final class RefreshDispatch {
    enum Result { IN_PROGRESS, MANUAL_PENDING, AUTOMATIC_PENDING, ACCEPTED, REJECTED }

    private RefreshDispatch() {}

    static Result request(boolean refreshing, boolean pending, boolean pendingManual,
                          boolean expedite, Predicate<Boolean> schedule) {
        if (refreshing) return Result.IN_PROGRESS;
        if (pending) return pendingManual ? Result.MANUAL_PENDING : Result.AUTOMATIC_PENDING;
        if (expedite && schedule.test(true)) return Result.ACCEPTED;
        return schedule.test(false) ? Result.ACCEPTED : Result.REJECTED;
    }
}
