package com.ast2012a.clinicalmaster;

import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

final class PdfTranslator {

    static final int MAX_CHARS = 4000;
    static final int ERR_NONE = 0;
    static final int ERR_OFFLINE = 1;
    static final int ERR_TIMEOUT = 2;
    static final int ERR_RATE = 3;
    static final int ERR_GENERIC = 4;

    private static final String ENDPOINT = "https://translate.googleapis.com/translate_a/single";
    private static final String USER_AGENT = "Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";
    private static final int GET_LIMIT = 1500;
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 12000;
    private static final int MAX_BODY_CHARS = 1_000_000;

    static final class Result {
        final String text;
        final String source;
        final int error;
        final boolean truncated;

        Result(String text, String source, int error, boolean truncated) {
            this.text = text;
            this.source = source;
            this.error = error;
            this.truncated = truncated;
        }

        static Result failure(int error) {
            return new Result(null, null, error, false);
        }
    }

    interface Callback {
        void onResult(Result result);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "pdf-translate");
        t.setDaemon(true);
        return t;
    });
    private final LruCache<String, Result> cache = new LruCache<>(64);
    private final AtomicInteger latest = new AtomicInteger();
    private volatile HttpURLConnection active;
    private volatile boolean shut = false;

    void translate(String raw, String target, Callback cb) {
        final int id = latest.incrementAndGet();
        abortActive();
        if (shut) return;
        final boolean[] cut = new boolean[1];
        final String text = prepare(raw, cut);
        final String tl = target == null || target.isEmpty() ? "en" : target;
        if (text.isEmpty()) {
            deliver(id, Result.failure(ERR_GENERIC), cb);
            return;
        }
        final String key = text + "\u0000" + tl;
        Result hit = cache.get(key);
        if (hit != null) {
            deliver(id, new Result(hit.text, hit.source, ERR_NONE, cut[0]), cb);
            return;
        }
        try {
            pool.execute(() -> {
                Result r = fetch(text, tl, id);
                if (r.error == ERR_NONE) cache.put(key, r);
                deliver(id, r.error == ERR_NONE ? new Result(r.text, r.source, ERR_NONE, cut[0]) : r, cb);
            });
        } catch (RejectedExecutionException e) {
            deliver(id, Result.failure(ERR_GENERIC), cb);
        }
    }

    void cancel() {
        latest.incrementAndGet();
        abortActive();
    }

    void shutdown() {
        shut = true;
        latest.incrementAndGet();
        HttpURLConnection c = active;
        active = null;
        pool.shutdownNow();
        if (c != null) {
            new Thread(c::disconnect, "pdf-translate-abort").start();
        }
    }

    private void abortActive() {
        final HttpURLConnection c = active;
        active = null;
        if (c == null) return;
        try {
            pool.execute(c::disconnect);
        } catch (RejectedExecutionException ignored) {
        }
    }

    private void deliver(final int id, final Result r, final Callback cb) {
        main.post(() -> {
            if (shut || latest.get() != id) return;
            cb.onResult(r);
        });
    }

    private static String prepare(String raw, boolean[] cut) {
        if (raw == null) return "";
        String t = raw.replaceAll("\\s+", " ").trim();
        if (t.length() <= MAX_CHARS) return t;
        cut[0] = true;
        int end = t.lastIndexOf(' ', MAX_CHARS);
        if (end < MAX_CHARS * 3 / 4) end = MAX_CHARS;
        return t.substring(0, end).trim();
    }

    private Result fetch(String text, String target, int id) {
        HttpURLConnection conn = null;
        try {
            String enc = URLEncoder.encode(text, "UTF-8");
            boolean post = enc.length() > GET_LIMIT;
            String base = ENDPOINT + "?client=gtx&sl=auto&tl=" + URLEncoder.encode(target, "UTF-8")
                    + "&dt=t&ie=UTF-8&oe=UTF-8";
            URL url = new URL(post ? base : base + "&q=" + enc);
            conn = (HttpURLConnection) url.openConnection();
            active = conn;
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setUseCaches(false);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            if (post) {
                byte[] body = ("q=" + enc).getBytes(StandardCharsets.UTF_8);
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setFixedLengthStreamingMode(body.length);
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8");
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(body);
                }
            } else {
                conn.setRequestMethod("GET");
            }
            int code = conn.getResponseCode();
            if (code == 429) return Result.failure(ERR_RATE);
            if (code != HttpURLConnection.HTTP_OK) return Result.failure(ERR_GENERIC);
            String json = readAll(conn.getInputStream());
            return parse(json);
        } catch (UnknownHostException | ConnectException | NoRouteToHostException e) {
            return Result.failure(ERR_OFFLINE);
        } catch (SocketTimeoutException e) {
            return Result.failure(ERR_TIMEOUT);
        } catch (IOException | JSONException | RuntimeException e) {
            return Result.failure(ERR_GENERIC);
        } finally {
            if (conn != null) {
                if (active == conn) active = null;
                try {
                    conn.disconnect();
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    private static String readAll(InputStream in) throws IOException {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[4096];
            int n;
            while ((n = r.read(buf)) != -1) {
                sb.append(buf, 0, n);
                if (sb.length() > MAX_BODY_CHARS) break;
            }
            return sb.toString();
        }
    }

    private static Result parse(String json) throws JSONException {
        JSONArray root = new JSONArray(json);
        JSONArray segs = root.optJSONArray(0);
        if (segs == null) return Result.failure(ERR_GENERIC);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < segs.length(); i++) {
            JSONArray seg = segs.optJSONArray(i);
            if (seg == null || seg.isNull(0)) continue;
            sb.append(seg.optString(0, ""));
        }
        String out = sb.toString().trim();
        if (out.isEmpty()) return Result.failure(ERR_GENERIC);
        String src = null;
        if (root.length() > 2 && !root.isNull(2)) src = root.optString(2, null);
        if (src == null || src.isEmpty()) {
            JSONArray alt = root.optJSONArray(8);
            JSONArray inner = alt == null ? null : alt.optJSONArray(0);
            if (inner != null && inner.length() > 0 && !inner.isNull(0)) src = inner.optString(0, null);
        }
        if (src != null && src.isEmpty()) src = null;
        return new Result(out, src, ERR_NONE, false);
    }
}
