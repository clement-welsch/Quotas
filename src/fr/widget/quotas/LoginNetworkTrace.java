package fr.widget.quotas;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.ArrayDeque;

/** Per-login access state and bounded event sequence. No addresses, network IDs or exception text. */
final class LoginNetworkTrace {
    enum Event {
        DEFAULT, LOST, BLOCKED, ALLOWED, WAIT_NETWORK, UNOBSERVED, BROWSER, STOP, RESUME,
        DNS_FAILED, DNS_RECOVERED, TCP4, TCP6, RECENT4, RECENT6, CONNECTED, FAILED, TIMEOUT, ENGINE_OK, ENGINE_FAILED
    }

    private final ArrayDeque<String> events = new ArrayDeque<>();
    private boolean truncated;
    private boolean blocked;

    synchronized void record(Event event) {
        append(event.name());
        if (event == Event.BLOCKED) blocked = true;
        if (event == Event.ALLOWED) {
            blocked = false;
            notifyAll();
        }
    }

    // Only the Android callback can lift a restriction. Closing the tunnel interrupts workers.
    synchronized void awaitAllowed() throws InterruptedException {
        if (blocked) record(Event.WAIT_NETWORK);
        while (blocked) wait();
    }

    void connecting(InetAddress address, boolean recent) {
        boolean v6 = address instanceof Inet6Address;
        record(recent ? (v6 ? Event.RECENT6 : Event.RECENT4) : (v6 ? Event.TCP6 : Event.TCP4));
    }

    synchronized void failed(int errno) {
        append("FAILED(errno=" + errno + ")");
    }

    private void append(String label) {
        if (events.size() == 24) {
            events.removeFirst();
            truncated = true;
        }
        events.addLast(label);
    }

    synchronized String report() {
        return (truncated ? "… " : "") + String.join(" › ", events);
    }
}
