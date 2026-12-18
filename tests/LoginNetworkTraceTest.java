package fr.widget.quotas;

import fr.widget.quotas.LoginNetworkTrace.Event;
import java.net.InetAddress;

public final class LoginNetworkTraceTest {
    public static void main(String[] args) throws Exception {
        LoginNetworkTrace trace = new LoginNetworkTrace();
        InetAddress v4 = InetAddress.getByAddress("private.invalid", new byte[4]);
        InetAddress v6 = InetAddress.getByAddress("private.invalid", new byte[16]);
        trace.record(Event.ALLOWED);
        trace.connecting(v6, false);
        trace.record(Event.CONNECTED);
        trace.record(Event.STOP);
        trace.record(Event.BLOCKED);
        trace.record(Event.DNS_FAILED);
        trace.connecting(v6, true);
        trace.failed(13);
        trace.record(Event.RESUME);
        if (!trace.report().equals("ALLOWED › TCP6 › CONNECTED › STOP › BLOCKED › DNS_FAILED › RECENT6 › FAILED(errno=13) › RESUME"))
            throw new AssertionError("event order or unsafe output");
        LoginNetworkTrace other = new LoginNetworkTrace();
        other.connecting(v4, false);
        other.connecting(v4, true);
        if (!other.report().equals("TCP4 › RECENT4")) throw new AssertionError("isolation");
        for (int i = 0; i < 25; i++) trace.record(Event.CONNECTED);
        if (!trace.report().equals("… " + "CONNECTED › ".repeat(23) + "CONNECTED"))
            throw new AssertionError("bounded history");
        System.out.println("Login network trace checks passed");
    }
}
