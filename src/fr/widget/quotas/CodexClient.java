package fr.widget.quotas;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;

import fr.widget.quotas.LoginNetworkTrace.Event;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Enumeration;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

final class CodexClient implements Closeable {
    private static final String STOP = "";
    // The pinned Codex engine allows up to 15 minutes to authorize the device.
    // Leave time after that for the engine to finish exchanging and saving credentials.
    private static final int LOGIN_COMPLETION_SECONDS = 16 * 60;
    private static final String LOGIN_COMPLETED = "account/login/completed";
    private final OpenAiTunnel tunnel;
    private final CodexRpcBudget quotaRefreshBudget;
    private final Process process;
    private final File authFile;
    private final boolean noAuthAtStart;
    private final long authModifiedAtStart;
    private final long authSizeAtStart;
    private volatile int loginPhase = R.string.login_ui_engine_started;
    private final BufferedWriter writer;
    private final BlockingQueue<String> incoming = new LinkedBlockingQueue<>();
    private int nextId;
    // Read and written only by the caller that serializes JSON-RPC requests.
    private final Map<String, JSONObject> loginCompletions = new LinkedHashMap<>();

    static CodexClient open(Context context) throws Exception {
        return open(context, null);
    }

    // Only the manual quota-refresh entry point supplies a cumulative budget.
    static CodexClient open(Context context, CodexRpcBudget quotaRefreshBudget) throws Exception {
        File workspace = new File(context.getNoBackupFilesDir(), "codex");
        if (!workspace.isDirectory() && !workspace.mkdirs()) throw new IOException("Codex directory");
        File certs = new File(context.getCacheDir(), "android-system-ca.pem");
        writeCertificates(certs);

        File executable = new File(context.getApplicationInfo().nativeLibraryDir, "libcodex.so");
        ProcessBuilder builder = new ProcessBuilder(executable.getPath(),
                "-c", "cli_auth_credentials_store=\"file\"", "--listen", "stdio://");
        builder.directory(workspace);
        builder.redirectError(new File("/dev/null"));
        Map<String, String> env = builder.environment();
        env.put("HOME", workspace.getPath());
        env.put("CODEX_HOME", workspace.getPath());
        env.put("TMPDIR", context.getCacheDir().getPath());
        env.put("SHELL", "/system/bin/sh");
        env.put("CODEX_CA_CERTIFICATE", certs.getPath());
        env.put("SSL_CERT_FILE", certs.getPath());
        OpenAiTunnel tunnel = new OpenAiTunnel();
        env.put("HTTPS_PROXY", tunnel.address());
        env.put("https_proxy", tunnel.address());

        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            tunnel.close();
            throw e;
        }

        CodexClient client = new CodexClient(process, tunnel, new File(workspace, "auth.json"),
                quotaRefreshBudget);
        try {
            JSONObject info = new JSONObject().put("name", "quotasapp")
                    .put("title", context.getString(R.string.app_name)).put("version", "1.2");
            client.request("initialize", new JSONObject().put("clientInfo", info));
            client.send(new JSONObject().put("method", "initialized").put("params", new JSONObject()));
            return client;
        } catch (Exception e) {
            client.close();
            throw e;
        }
    }

    private CodexClient(Process process, OpenAiTunnel tunnel, File authFile,
                        CodexRpcBudget quotaRefreshBudget) {
        this.process = process;
        this.quotaRefreshBudget = quotaRefreshBudget;
        this.tunnel = tunnel;
        this.authFile = authFile;
        noAuthAtStart = !authFile.exists();
        authModifiedAtStart = authFile.lastModified();
        authSizeAtStart = authFile.length();
        writer = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
        Thread reader = new Thread(() -> read(process.getInputStream()), "codex-stdio");
        reader.setDaemon(true);
        reader.start();
    }

    private static void writeCertificates(File bundle) throws Exception {
        KeyStore android = KeyStore.getInstance("AndroidCAStore");
        android.load(null);
        int count = 0;
        try (PrintWriter output = new PrintWriter(bundle, "US-ASCII")) {
            Base64.Encoder encoder = Base64.getMimeEncoder(64, new byte[]{'\n'});
            Enumeration<String> aliases = android.aliases();
            while (aliases.hasMoreElements()) {
                String alias = aliases.nextElement();
                if (!alias.startsWith("system:")) continue;
                output.println("-----BEGIN CERTIFICATE-----");
                output.println(encoder.encodeToString(android.getCertificate(alias).getEncoded()));
                output.println("-----END CERTIFICATE-----");
                count++;
            }
            if (count == 0 || output.checkError()) throw new IOException("Android certificate bundle");
        }
    }

    private void read(InputStream source) {
        try (BufferedReader input = new BufferedReader(new InputStreamReader(source, StandardCharsets.UTF_8))) {
            String line;
            while ((line = input.readLine()) != null) {
                if (!line.trim().isEmpty()) incoming.add(line);
            }
        } catch (IOException ignored) {
        } finally {
            incoming.add(STOP);
        }
    }

    static final class RequestRefused extends IOException {}

    JSONObject request(String method, JSONObject params) throws Exception {
        if (quotaRefreshBudget != null) quotaRefreshBudget.remainingNanos();
        int id = ++nextId;
        send(new JSONObject().put("id", id).put("method", method).put("params", params));
        JSONObject response = await(message -> message.optInt("id", -1) == id, 40, quotaRefreshBudget);
        if (response.has("error")) {
            JSONObject error = response.optJSONObject("error");
            if (error != null && CodexSession.isUnauthorizedQuotaRead(method,
                    error.optInt("code", 0), error.optString("message", ""))) {
                throw new CodexSession.Unauthorized();
            }
            // Do not export the provider payload: it may contain account metadata.
            throw new RequestRefused();
        }
        return response.getJSONObject("result");
    }

    JSONObject waitForLogin(String loginId) throws Exception {
        loginPhase = R.string.login_ui_engine_waiting;
        try {
            JSONObject result = loginCompletions.remove(loginId);
            if (result == null) {
                result = await(message -> {
                    JSONObject params = message.optJSONObject("params");
                    return LOGIN_COMPLETED.equals(message.optString("method")) && params != null
                            && loginId.equals(params.optString("loginId"));
                }, LOGIN_COMPLETION_SECONDS).getJSONObject("params");
                result = safeLoginResult(result);
            }
            loginPhase = result.optBoolean("success") ? R.string.login_ui_engine_confirmed : R.string.login_ui_engine_rejected;
            return result;
        } catch (java.net.SocketTimeoutException e) {
            loginPhase = R.string.login_ui_engine_timed_out;
            throw e;
        } catch (Exception e) {
            loginPhase = process.isAlive() ? R.string.login_ui_engine_interrupted : R.string.login_ui_engine_stopped;
            throw e;
        }
    }

    private Runnable stopObservation;

    void observeLoginNetwork(Context app, LoginNetworkTrace trace) {
        tunnel.loginTrace = trace;
        ConnectivityManager manager = app.getSystemService(ConnectivityManager.class);
        ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network network) { trace.record(Event.DEFAULT); }
            @Override public void onLost(Network network) { trace.record(Event.LOST); }
            @Override public void onBlockedStatusChanged(Network network, boolean blocked) {
                trace.record(blocked ? Event.BLOCKED : Event.ALLOWED);
            }
        };
        try {
            manager.registerDefaultNetworkCallback(callback);
            stopObservation = () -> manager.unregisterNetworkCallback(callback);
        } catch (RuntimeException unavailable) {
            // Diagnostics must never prevent device authorization.
            trace.record(Event.UNOBSERVED);
        }
    }

    String loginDiagnostic(Context context) {
        return context.getString(R.string.login_ui_engine_report, context.getString(loginPhase),
                context.getString(sessionWritten() ? R.string.login_ui_session_written : R.string.login_ui_session_not_written),
                context.getString(process.isAlive() ? R.string.login_ui_engine_active : R.string.login_ui_engine_inactive),
                context.getString(R.string.login_ui_tunnel_report, tunnel.authDiagnosticCounts()));
    }

    boolean startedWithoutSession() {
        return noAuthAtStart;
    }

    boolean sessionWritten() {
        return authFile.isFile() && authFile.length() > 0 && (noAuthAtStart
                || authFile.lastModified() != authModifiedAtStart || authFile.length() != authSizeAtStart);
    }

    /** Erase only the engine-owned local credential file, never export or inspect it. */
    static void removeLocalSession(Context context) throws IOException {
        File workspace = new File(context.getNoBackupFilesDir(), "codex");
        java.nio.file.Files.deleteIfExists(new File(workspace, "auth.json").toPath());
    }

    void awaitStopped() throws IOException, InterruptedException {
        if (!process.waitFor(5, TimeUnit.SECONDS)) throw new IOException("Codex did not stop");
    }

    private static JSONObject safeLoginResult(JSONObject params) throws org.json.JSONException {
        boolean ok = params.optBoolean("success");
        JSONObject safe = new JSONObject().put("success", ok);
        if (!ok) safe.put("category", CodexLoginProtocol.failure(params.optString("error", "")).name());
        return safe;
    }

    private void retainLoginCompletion(JSONObject message) throws org.json.JSONException {
        if (!LOGIN_COMPLETED.equals(message.optString("method"))) return;
        JSONObject params = message.optJSONObject("params");
        if (params == null) return;
        String loginId = params.optString("loginId", "");
        if (loginId.isEmpty() || params.isNull("loginId")) return;
        if (loginCompletions.size() >= 8) {
            loginCompletions.remove(loginCompletions.keySet().iterator().next());
        }
        // Keep only the correlation ID and success, not server error payloads.
        loginCompletions.put(loginId, safeLoginResult(params));
    }

    private JSONObject await(Predicate<JSONObject> matches, int seconds) throws Exception {
        return await(matches, seconds, null);
    }

    private JSONObject await(Predicate<JSONObject> matches, int seconds, CodexRpcBudget budget) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (true) {
            long remaining = Math.max(0, deadline - System.nanoTime());
            if (budget != null) remaining = budget.limitWaitNanos(remaining);
            String line = incoming.poll(remaining, TimeUnit.NANOSECONDS);
            if (line == null) throw new java.net.SocketTimeoutException("Codex timed out");
            if (line.isEmpty()) throw new IOException("Codex stopped");
            JSONObject message = new JSONObject(line);
            if (matches.test(message)) return message;
            retainLoginCompletion(message);
        }
    }

    private void send(JSONObject message) throws IOException {
        writer.write(message.toString());
        writer.newLine();
        writer.flush();
    }

    @Override public void close() {
        if (stopObservation != null) {
            try { stopObservation.run(); } catch (RuntimeException ignored) { }
            stopObservation = null;
        }
        process.destroyForcibly();
        tunnel.close();
        try { writer.close(); } catch (IOException ignored) { }
    }
}
