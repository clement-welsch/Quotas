package fr.widget.quotas;

import java.net.InetAddress;
import java.util.concurrent.TimeUnit;

public final class RecentAuthAddressTest {
    public static void main(String[] args) throws Exception {
        long[] now = {0};
        RecentAuthAddress cache = new RecentAuthAddress(() -> now[0]);
        InetAddress one = InetAddress.getLoopbackAddress();
        InetAddress two = InetAddress.getByAddress(new byte[]{127, 0, 0, 2});
        check(cache.get() == null);
        cache.remember(one);
        check(new RecentAuthAddress(() -> now[0]).get() == null);
        now[0] = TimeUnit.SECONDS.toNanos(119);
        check(cache.get() == one);
        now[0] = TimeUnit.MINUTES.toNanos(2);
        check(cache.get() == null); // Reads don't extend the lifetime.
        cache.remember(two);
        cache.forget(one);
        check(cache.get() == two);
        cache.forget(two);
        check(cache.get() == null);
        cache.remember(one);
        cache.clear();
        check(cache.get() == null);
        System.out.println("7 recent auth address checks passed");
    }
    private static void check(boolean value) {
        if (!value) throw new AssertionError("Recent auth address expectation failed");
    }
}
