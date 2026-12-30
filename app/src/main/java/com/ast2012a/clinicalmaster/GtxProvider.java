package com.ast2012a.clinicalmaster;

import android.content.Context;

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
import java.util.ArrayList;
import java.util.List;

final class GtxProvider implements TranslationProvider {
    private static final String ENDPOINT = "https://translate.googleapis.com/translate_a/single";
    private static final String USER_AGENT = "Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";
    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 12000;
    private static final int MAX_BODY_CHARS = 1_000_000;

    private volatile HttpURLConnection active;

    @Override
    public String id() {
        return "gtx";
    }

    @Override
    public boolean online() {
        return true;
    }

    @Override
    public boolean usable(Context context, String source, String target) {
        return true;
    }

    @Override
    public Out translate(String text, String source, String target, Control control) throws Failure {
        String json = request(text, "auto", target, "&dt=t");
        try {
            return parse(json);
        } catch (JSONException e) {
            throw new Failure(PdfTranslator.ERR_GENERIC, e);
        }
    }

    Dict dictionary(String word, String source, String target) throws Failure {
        String sl = source == null || source.isEmpty() || source.equals("und") || source.equals("other") ? "auto" : source;
        String json = request(word, sl, target, "&dt=t&dt=bd&dt=md");
        try {
            JSONArray root = new JSONArray(json);
            Out main = parse(json);
            List<Alt> alts = new ArrayList<>();
            JSONArray bd = root.optJSONArray(1);
            if (bd != null) {
                for (int i = 0; i < bd.length(); i++) {
                    JSONArray e = bd.optJSONArray(i);
                    if (e == null) continue;
                    String pos = e.optString(0, "");
                    JSONArray terms = e.optJSONArray(1);
                    if (terms == null) continue;
                    List<String> list = new ArrayList<>();
                    for (int j = 0; j < terms.length() && j < 8; j++) {
                        String s = terms.optString(j, "");
                        if (!s.isEmpty()) list.add(s);
                    }
                    if (!list.isEmpty()) alts.add(new Alt(pos, list));
                }
            }
            List<String> defs = new ArrayList<>();
            JSONArray md = root.length() > 12 ? root.optJSONArray(12) : null;
            if (md != null) {
                for (int i = 0; i < md.length() && defs.size() < 4; i++) {
                    JSONArray e = md.optJSONArray(i);
                    if (e == null) continue;
                    JSONArray ds = e.optJSONArray(1);
                    if (ds == null) continue;
                    for (int j = 0; j < ds.length() && defs.size() < 4; j++) {
                        JSONArray d = ds.optJSONArray(j);
                        if (d == null) continue;
                        String s = d.optString(0, "");
                        if (!s.isEmpty()) defs.add(s);
                    }
                }
            }
            return new Dict(main.text, main.source, alts, defs);
        } catch (JSONException e) {
            throw new Failure(PdfTranslator.ERR_GENERIC, e);
        }
    }

    @Override
    public void abort() {
        final HttpURLConnection c = active;
        active = null;
        if (c == null) return;
        Thread t = new Thread(() -> {
            try {
                c.disconnect();
            } catch (RuntimeException ignored) {
            }
        }, "gtx-abort");
        t.setDaemon(true);
        t.start();
    }

    private String request(String text, String sl, String tl, String dt) throws Failure {
        if (PrivacyGuard.blocks(text)) throw new Failure(PdfTranslator.ERR_GENERIC);
        HttpURLConnection conn = null;
        try {
            String enc = URLEncoder.encode(text, "UTF-8");
            boolean post = true;
            String base = ENDPOINT + "?client=gtx&sl=" + URLEncoder.encode(sl, "UTF-8") + "&tl=" + URLEncoder.encode(tl, "UTF-8")
                    + dt + "&ie=UTF-8&oe=UTF-8";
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
            if (code == 429) throw new Failure(PdfTranslator.ERR_RATE);
            if (code != HttpURLConnection.HTTP_OK) throw new Failure(PdfTranslator.ERR_GENERIC);
            return readAll(conn.getInputStream());
        } catch (UnknownHostException | ConnectException | NoRouteToHostException e) {
            throw new Failure(PdfTranslator.ERR_OFFLINE, e);
        } catch (SocketTimeoutException e) {
            throw new Failure(PdfTranslator.ERR_TIMEOUT, e);
        } catch (IOException | RuntimeException e) {
            throw new Failure(PdfTranslator.ERR_GENERIC, e);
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

    private static Out parse(String json) throws JSONException, Failure {
        JSONArray root = new JSONArray(json);
        JSONArray segs = root.optJSONArray(0);
        if (segs == null) throw new Failure(PdfTranslator.ERR_GENERIC);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < segs.length(); i++) {
            JSONArray seg = segs.optJSONArray(i);
            if (seg == null || seg.isNull(0)) continue;
            sb.append(seg.optString(0, ""));
        }
        String out = sb.toString().trim();
        if (out.isEmpty()) throw new Failure(PdfTranslator.ERR_GENERIC);
        String src = null;
        if (root.length() > 2 && !root.isNull(2)) src = root.optString(2, null);
        if (src == null || src.isEmpty()) {
            JSONArray alt = root.length() > 8 ? root.optJSONArray(8) : null;
            JSONArray inner = alt == null ? null : alt.optJSONArray(0);
            if (inner != null && inner.length() > 0 && !inner.isNull(0)) src = inner.optString(0, null);
        }
        if (src != null && src.isEmpty()) src = null;
        return new Out(out, src);
    }
}
