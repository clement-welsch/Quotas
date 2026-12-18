package fr.widget.quotas;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class AuthDnsRetryTest {
    public static void main(String[] args) throws Exception {
        InetAddress local = InetAddress.getLoopbackAddress();
        List<Long> pauses = new ArrayList<>();
        check(AuthDnsRetry.recover(() -> local, pauses::add) == local);
        check(pauses.equals(Arrays.asList(250L)));
        pauses.clear();
        int[] queries = {0};
        check(AuthDnsRetry.recover(() -> ++queries[0] == 2 ? local : null, pauses::add) == local);
        check(queries[0] == 2 && pauses.equals(Arrays.asList(250L, 750L)));
        queries[0] = 0;
        check(AuthDnsRetry.recover(() -> { queries[0]++; return null; }, millis -> {}) == null);
        check(queries[0] == 2);
        try {
            AuthDnsRetry.recover(() -> { throw new AssertionError("query after interrupt"); },
                    millis -> { throw new InterruptedException(); });
            throw new AssertionError("missing interrupt");
        } catch (InterruptedException expected) { }
        System.out.println("7 DNS retry checks passed");
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError("DNS retry expectation failed");
    }
}
