package fr.widget.quotas;

import java.net.InetAddress;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** One instance per tunnel, for the fixed OpenAI auth hostname only. */
final class RecentAuthAddress {
    private static final long MAX_AGE = TimeUnit.MINUTES.toNanos(2);
    private final LongSupplier clock;
    private InetAddress address;
    private long recorded;

    RecentAuthAddress(LongSupplier clock) { this.clock = clock; }

    /** Called only after a normal DNS result led to a successful TCP connection. */
    synchronized void remember(InetAddress connected) {
        address = connected;
        recorded = clock.getAsLong();
    }

    synchronized InetAddress get() {
        long age = clock.getAsLong() - recorded;
        return age >= 0 && age < MAX_AGE ? address : null;
    }

    synchronized void forget(InetAddress failed) {
        if (failed.equals(address)) address = null;
    }

    synchronized void clear() { address = null; }
}
