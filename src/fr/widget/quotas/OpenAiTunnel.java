package fr.widget.quotas;

import android.net.DnsResolver;
import android.os.CancellationSignal;
import android.system.ErrnoException;

import fr.widget.quotas.LoginNetworkTrace.Event;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Resolves OpenAI hosts with Android's resolver and passes TLS through unchanged. */
final class OpenAiTunnel implements Closeable {
    private static final Set<String> HOSTS = new HashSet<>(Arrays.asList("auth.openai.com", "chatgpt.com", "api.openai.com"));
    private final String secret = UUID.randomUUID().toString();
    private final String credentials = Base64.getEncoder().encodeToString(
            ("widget:" + secret).getBytes(StandardCharsets.US_ASCII));
    private final ServerSocket server;
    volatile LoginNetworkTrace loginTrace;
    private final AtomicInteger authConnected = new AtomicInteger();
    private final AtomicInteger authDnsFailed = new AtomicInteger();
    private final AtomicInteger authDnsRecovered = new AtomicInteger();
    private final AtomicInteger authRecentAddressConnected = new AtomicInteger();
    private final RecentAuthAddress authRecentAddress = new RecentAuthAddress(System::nanoTime);
    private final AtomicInteger authTcpFailed = new AtomicInteger();
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private final ExecutorService workers = Executors.newCachedThreadPool();

    OpenAiTunnel() throws IOException {
        server = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
        workers.execute(this::accept);
    }

    String address() {
        return "http://widget:" + secret + "@127.0.0.1:" + server.getLocalPort();
    }

    // Only totals are reported; the tunnel does not inspect TLS, paths or credentials.
    Object[] authDiagnosticCounts() {
        return new Object[]{authConnected.get(), authDnsFailed.get(), authDnsRecovered.get(),
                authRecentAddressConnected.get(), authTcpFailed.get()};
    }

    private void accept() {
        while (!server.isClosed()) {
            try {
                Socket local = server.accept();
                sockets.add(local);
                if (server.isClosed()) {
                    closeSocket(local);
                    break;
                }
                workers.execute(() -> connect(local));
            } catch (IOException | java.util.concurrent.RejectedExecutionException e) {
                break;
            }
        }
    }

    private void connect(Socket accepted) {
        try (Socket local = accepted) {
            local.setSoTimeout(10000);
            InputStream fromApp = new BufferedInputStream(local.getInputStream());
            OutputStream toApp = local.getOutputStream();
            String[] request = readLine(fromApp).split(" ");
            boolean authorized = false;
            for (int i = 0; i < 32; i++) {
                String header = readLine(fromApp);
                if (header.isEmpty()) break;
                String prefix = "proxy-authorization:";
                if (header.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    authorized = header.substring(prefix.length()).trim().equals("Basic " + credentials);
                }
            }
            if (!authorized) {
                reply(toApp, "407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"local\"");
                return;
            }
            if (request.length != 3 || !"CONNECT".equals(request[0]) || !request[1].endsWith(":443")) {
                reply(toApp, "403 Forbidden");
                return;
            }
            String host = request[1].substring(0, request[1].length() - 4);
            if (!HOSTS.contains(host)) {
                reply(toApp, "403 Forbidden");
                return;
            }
            try (Socket remote = new Socket()) {
                sockets.add(remote);
                try {
                    boolean auth = "auth.openai.com".equals(host);
                    LoginNetworkTrace trace = auth ? loginTrace : null;
                    if (trace != null) trace.awaitAllowed();
                    InetSocketAddress target = new InetSocketAddress(host, 443);
                    InetAddress recent = null;
                    if (target.isUnresolved() && auth) {
                        if (trace != null) trace.record(Event.DNS_FAILED);
                        authDnsFailed.incrementAndGet();
                        InetAddress recovered = AuthDnsRetry.recover(() -> {
                            if (server.isClosed()) throw new InterruptedException();
                            if (trace != null) trace.awaitAllowed();
                            InetAddress address = freshSystemLookup(host);
                            if (address == null) authDnsFailed.incrementAndGet();
                            return address;
                        }, Thread::sleep);
                        if (recovered != null) {
                            if (trace != null) trace.record(Event.DNS_RECOVERED);
                            authDnsRecovered.incrementAndGet();
                            target = new InetSocketAddress(recovered, 443);
                        } else {
                            recent = authRecentAddress.get();
                            if (recent != null) target = new InetSocketAddress(recent, 443);
                        }
                    }
                    if (target.isUnresolved()) {
                        if (auth) reply(toApp, "502 Bad Gateway");
                        return;
                    }
                    try {
                        if (trace != null) {
                            trace.awaitAllowed();
                            trace.connecting(target.getAddress(), recent != null);
                        }
                        remote.connect(target, 10000);
                        if (trace != null) trace.record(Event.CONNECTED);
                    } catch (IOException failed) {
                        if (trace != null) {
                            if (failed.getCause() instanceof ErrnoException) {
                                trace.failed(((ErrnoException) failed.getCause()).errno);
                            } else {
                                trace.record(failed instanceof java.net.SocketTimeoutException ? Event.TIMEOUT : Event.FAILED);
                            }
                        }
                        if (auth) authTcpFailed.incrementAndGet();
                        if (recent != null) authRecentAddress.forget(recent);
                        throw failed;
                    }
                    if (auth) {
                        authConnected.incrementAndGet();
                        if (recent == null) authRecentAddress.remember(remote.getInetAddress());
                        else authRecentAddressConnected.incrementAndGet();
                    }
                    local.setSoTimeout(0);
                    reply(toApp, "200 Connection established");
                    workers.execute(() -> forward(fromApp, remote, local));
                    forward(remote.getInputStream(), local, remote);
                } finally {
                    sockets.remove(remote);
                }
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (IOException | java.util.concurrent.RejectedExecutionException ignored) {
            // The caller handles a failed or closed TLS connection.
        } finally {
            sockets.remove(accepted);
        }
    }

    /** Refresh a failed lookup through Android's default-network resolver, not an alternate DNS. */
    private static InetAddress freshSystemLookup(String host) throws InterruptedException {
        CancellationSignal cancel = new CancellationSignal();
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<InetAddress> result = new AtomicReference<>();
        try {
            DnsResolver.getInstance().query(null, host,
                    DnsResolver.FLAG_NO_CACHE_LOOKUP | DnsResolver.FLAG_NO_RETRY,
                    Runnable::run, cancel, new DnsResolver.Callback<List<InetAddress>>() {
                        @Override public void onAnswer(List<InetAddress> answer, int rcode) {
                            if (rcode == 0 && !answer.isEmpty()) result.set(answer.get(0));
                            finished.countDown();
                        }

                        @Override public void onError(DnsResolver.DnsException ignored) {
                            finished.countDown();
                        }
                    });
            return finished.await(2, TimeUnit.SECONDS) ? result.get() : null;
        } catch (SecurityException unavailable) {
            return null;
        } finally {
            if (finished.getCount() != 0) cancel.cancel();
        }
    }

    private static String readLine(InputStream input) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        while (line.size() < 2048) {
            int value = input.read();
            if (value == '\n') return line.toString("US-ASCII").trim();
            if (value == -1) break;
            line.write(value);
        }
        throw new IOException("Incomplete proxy header");
    }

    private static void reply(OutputStream out, String status) throws IOException {
        out.write(("HTTP/1.1 " + status + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    private static void forward(InputStream in, Socket out, Socket peer) {
        try {
            OutputStream stream = out.getOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) stream.write(buffer, 0, count);
            out.shutdownOutput();
        } catch (IOException e) {
            closeSocket(out);
            closeSocket(peer);
        }
    }

    private static void closeSocket(Socket socket) {
        try { socket.close(); } catch (IOException ignored) { }
    }

    @Override public void close() {
        try { server.close(); } catch (IOException ignored) { }
        workers.shutdownNow();
        authRecentAddress.clear();
        for (Socket socket : sockets) closeSocket(socket);
    }
}
