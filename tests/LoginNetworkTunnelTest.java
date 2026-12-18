package fr.widget.quotas;

import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/** Run in a dedicated JDK 17 JVM. Only loopback traffic, no external DNS or credentials. */
public final class LoginNetworkTunnelTest {
    public static void main(String[] args) throws Exception {
        if (System.getProperty("jdk.net.hosts.file") == null
                || !java.net.InetAddress.getByName("auth.openai.com").isLoopbackAddress())
            throw new AssertionError("isolated hosts file required");
        checkBlockedConnect(false);
        checkBlockedConnect(true);
        System.out.println("Blocked CONNECT, resume and cancellation passed");
    }

    private static void checkBlockedConnect(boolean cancel) throws Exception {
        LoginNetworkTrace trace = new LoginNetworkTrace();
        try (OpenAiTunnel tunnel = new OpenAiTunnel()) {
            tunnel.loginTrace = trace;
            trace.record(LoginNetworkTrace.Event.BLOCKED);
            URI proxy = URI.create(tunnel.address());
            try (Socket client = new Socket(proxy.getHost(), proxy.getPort())) {
                String basic = Base64.getEncoder().encodeToString(proxy.getUserInfo().getBytes(StandardCharsets.US_ASCII));
                client.getOutputStream().write(("CONNECT auth.openai.com:443 HTTP/1.1\r\n"
                        + "Proxy-Authorization: Basic " + basic + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                awaitEvent(trace, "WAIT_NETWORK");
                if (!trace.report().equals("BLOCKED › WAIT_NETWORK")) throw new AssertionError(trace.report());
                if (cancel) {
                    tunnel.close();
                    client.setSoTimeout(3000);
                    if (client.getInputStream().read() != -1) throw new AssertionError("tunnel still open");
                } else {
                    trace.record(LoginNetworkTrace.Event.ALLOWED);
                    awaitEvent(trace, "TCP4");
                    if (!trace.report().contains("ALLOWED › TCP4")) throw new AssertionError(trace.report());
                }
            }
        }
        if (cancel && trace.report().contains("TCP4")) throw new AssertionError("connect after cancellation");
    }

    private static void awaitEvent(LoginNetworkTrace trace, String event) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (!trace.report().contains(event)) {
            if (System.nanoTime() >= end || trace.report().contains("FAILED") || trace.report().contains("CONNECTED"))
                throw new AssertionError(trace.report());
            Thread.sleep(5);
        }
    }
}
