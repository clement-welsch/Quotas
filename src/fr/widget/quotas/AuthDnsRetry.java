package fr.widget.quotas;

import java.net.InetAddress;

/** Bound the retries after a failed auth-host lookup; no alternate hosts or resolvers. */
final class AuthDnsRetry {
    interface Lookup { InetAddress resolve() throws InterruptedException; }
    interface Delay { void pause(long millis) throws InterruptedException; }
    private AuthDnsRetry() {}

    static InetAddress recover(Lookup lookup, Delay delay) throws InterruptedException {
        for (long millis : new long[]{250, 750}) {
            delay.pause(millis);
            InetAddress address = lookup.resolve();
            if (address != null) return address;
        }
        return null;
    }
}
