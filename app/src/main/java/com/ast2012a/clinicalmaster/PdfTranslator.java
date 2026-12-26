package com.ast2012a.clinicalmaster;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

final class PdfTranslator {
    static final int MAX_TOTAL_CHARS = 60000;
    static final int ERR_NONE = 0;
    static final int ERR_OFFLINE = 1;
    static final int ERR_TIMEOUT = 2;
    static final int ERR_RATE = 3;
    static final int ERR_GENERIC = 4;

    private static final int CHUNK = 1000;
    private static final long JOB_DEADLINE_MS = 10L * 60L * 1000L;

    static final class Result {
        final String text;
        final String source;
        final int error;
        final boolean truncated;
        final boolean skipped;
        final String provider;
        final List<String> originals;
        final List<String> parts;

        Result(String text, String source, int error, boolean truncated, boolean skipped, String provider,
               List<String> originals, List<String> parts) {
            this.text = text;
            this.source = source;
            this.error = error;
            this.truncated = truncated;
            this.skipped = skipped;
            this.provider = provider;
            this.originals = originals;
            this.parts = parts;
        }

        static Result failure(int error) {
            return new Result(null, null, error, false, false, null, null, null);
        }
    }

    static final class DictResult {
        final String main;
        final String source;
        final List<TranslationProvider.Alt> alternatives;
        final List<String> definitions;
        final boolean onlineData;
        final boolean skipped;
        final int error;

        DictResult(String main, String source, List<TranslationProvider.Alt> alternatives, List<String> definitions,
                   boolean onlineData, boolean skipped, int error) {
            this.main = main;
            this.source = source;
            this.alternatives = alternatives;
            this.definitions = definitions;
            this.onlineData = onlineData;
            this.skipped = skipped;
            this.error = error;
        }
    }

    interface Callback {
        void onResult(Result result);
    }

    interface Progress {
        void onProgress(int done, int total);
    }

    interface DictCallback {
        void onResult(DictResult result);
    }

    private static final class Unit {
        String text;
        String lang;
        boolean keep;

        Unit(String text, String lang, boolean keep) {
            this.text = text;
            this.lang = lang;
            this.keep = keep;
        }
    }

    private static final class Cancelled extends Exception {
    }

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "pdf-translate");
        t.setDaemon(true);
        return t;
    });
    private final AtomicInteger latest = new AtomicInteger();
    private final OfflineProvider offline = new OfflineProvider();
    private final GtxProvider online = new GtxProvider();
    private volatile boolean shut = false;

    PdfTranslator(Context context) {
        this.ctx = context.getApplicationContext();
    }

    void translate(String raw, String target, Callback cb) {
        List<String> paragraphs = new ArrayList<>();
        if (raw != null) {
            if (raw.indexOf('\n') >= 0) {
                paragraphs.addAll(TextCleaner.fromText(raw));
            } else {
                String t = raw.replaceAll("\\s+", " ").trim();
                if (!t.isEmpty()) paragraphs.add(t);
            }
        }
        translateParagraphs(paragraphs, "", -1, target, null, cb);
    }

    void translateParagraphs(final List<String> paragraphs, final String docHash, final int page, final String target,
                             final Progress progress, final Callback cb) {
        final int id = latest.incrementAndGet();
        abortProviders();
        if (shut) return;
        final String tl = target == null || target.isEmpty() ? "en" : target;
        if (paragraphs == null || paragraphs.isEmpty()) {
            deliver(id, Result.failure(ERR_GENERIC), cb);
            return;
        }
        final List<String> input = new ArrayList<>(paragraphs);
        try {
            pool.execute(() -> {
                Result r;
                try {
                    r = process(input, docHash == null ? "" : docHash, page, tl, id, progress);
                } catch (Cancelled c) {
                    return;
                } catch (Throwable t) {
                    r = Result.failure(ERR_GENERIC);
                }
                deliver(id, r, cb);
            });
        } catch (RejectedExecutionException e) {
            deliver(id, Result.failure(ERR_GENERIC), cb);
        }
    }

    void dictionary(final String word, final String target, final boolean forceOnline, final DictCallback cb) {
        final int id = latest.incrementAndGet();
        abortProviders();
        if (shut) return;
        final String tl = target == null || target.isEmpty() ? "en" : target;
        try {
            pool.execute(() -> {
                DictResult r;
                try {
                    r = lookup(word == null ? "" : word.trim(), tl, forceOnline, id);
                } catch (Cancelled c) {
                    return;
                } catch (Throwable t) {
                    r = new DictResult(null, null, null, null, false, false, ERR_GENERIC);
                }
                final DictResult fr = r;
                main.post(() -> {
                    if (shut || latest.get() != id) return;
                    cb.onResult(fr);
                });
            });
        } catch (RejectedExecutionException e) {
            main.post(() -> cb.onResult(new DictResult(null, null, null, null, false, false, ERR_GENERIC)));
        }
    }

    void cancel() {
        latest.incrementAndGet();
        abortProviders();
    }

    void shutdown() {
        shut = true;
        latest.incrementAndGet();
        abortProviders();
        pool.shutdownNow();
    }

    private void abortProviders() {
        offline.abort();
        online.abort();
    }

    private void deliver(final int id, final Result r, final Callback cb) {
        main.post(() -> {
            if (shut || latest.get() != id) return;
            cb.onResult(r);
        });
    }

    private boolean cancelled(int id) {
        return shut || latest.get() != id || Thread.currentThread().isInterrupted();
    }

    private List<TranslationProvider> chain() {
        List<TranslationProvider> list = new ArrayList<>(2);
        boolean consent = OnlineConsent.granted(ctx);
        if (OcrSettings.providerOrder(ctx) == OcrSettings.PROVIDER_ONLINE_FIRST) {
            if (consent) list.add(online);
            list.add(offline);
        } else {
            list.add(offline);
            if (consent) list.add(online);
        }
        return list;
    }

    private static String base(String lang) {
        if (lang == null) return "";
        int i = lang.indexOf('-');
        return (i > 0 ? lang.substring(0, i) : lang).toLowerCase(Locale.ROOT);
    }

    private static String detect(String sentence) {
        String g = OcrText.guessLang(sentence);
        if (g.equals("other")) {
            String id = MlKitLangId.identify(sentence);
            if (!id.equals("und")) return base(id);
        }
        return g;
    }

    private List<Unit> units(String paragraph, String tbase) {
        List<Unit> out = new ArrayList<>();
        for (String s : TextCleaner.sentences(paragraph)) {
            String lang = detect(s);
            Unit last = out.isEmpty() ? null : out.get(out.size() - 1);
            if (lang.equals("und") && last != null) {
                last.text = last.text + " " + s;
                continue;
            }
            if (last != null && last.lang.equals("und") && !lang.equals("und")) {
                last.lang = lang;
                last.keep = lang.equals(tbase);
                last.text = last.text + " " + s;
                continue;
            }
            if (last != null && last.lang.equals(lang) && last.text.length() + s.length() + 1 <= CHUNK) {
                last.text = last.text + " " + s;
                continue;
            }
            out.add(new Unit(s, lang, lang.equals(tbase)));
        }
        List<Unit> split = new ArrayList<>();
        for (Unit u : out) {
            if (u.text.length() <= CHUNK) {
                split.add(u);
                continue;
            }
            for (String piece : splitLong(u.text)) split.add(new Unit(piece, u.lang, u.keep));
        }
        return split;
    }

    private static List<String> splitLong(String text) {
        List<String> out = new ArrayList<>();
        String rest = text;
        while (rest.length() > CHUNK) {
            int cut = -1;
            String[] seps = {". ", "\u061f ", "; ", ", ", "\u060c ", " "};
            for (String sep : seps) {
                int i = rest.lastIndexOf(sep, CHUNK);
                if (i > CHUNK / 3) {
                    cut = i + sep.length();
                    break;
                }
            }
            if (cut < 0) {
                cut = CHUNK;
                if (Character.isHighSurrogate(rest.charAt(cut - 1))) cut--;
            }
            out.add(rest.substring(0, cut).trim());
            rest = rest.substring(cut).trim();
        }
        if (!rest.isEmpty()) out.add(rest);
        return out;
    }

    private Result process(List<String> paragraphs, String docHash, int page, String target, int id, Progress progress) throws Cancelled {
        boolean truncated = false;
        List<String> input = new ArrayList<>();
        int total = 0;
        for (String p : paragraphs) {
            String t = p.replaceAll("[ \\t]+", " ").trim();
            if (t.isEmpty()) continue;
            if (total + t.length() > MAX_TOTAL_CHARS) {
                truncated = true;
                int room = MAX_TOTAL_CHARS - total;
                if (room > 200) {
                    int end = t.lastIndexOf(' ', room);
                    if (end < room * 3 / 4) {
                        end = room;
                        if (Character.isHighSurrogate(t.charAt(end - 1))) end--;
                    }
                    input.add(t.substring(0, end).trim());
                }
                break;
            }
            input.add(t);
            total += t.length() + 1;
        }
        if (input.isEmpty()) return Result.failure(ERR_GENERIC);
        String tbase = base(target);
        boolean parentheses = OcrSettings.termParentheses(ctx);
        List<List<Unit>> all = new ArrayList<>();
        int work = 0;
        boolean anyTranslate = false;
        for (String p : input) {
            List<Unit> u = units(p, tbase);
            all.add(u);
            for (Unit x : u) {
                if (!x.keep) {
                    work++;
                    anyTranslate = true;
                }
            }
        }
        List<String> parts = new ArrayList<>();
        if (!anyTranslate) {
            parts.addAll(input);
            return new Result(join(parts), tbase, ERR_NONE, truncated, true, null, input, parts);
        }
        long deadline = System.currentTimeMillis() + JOB_DEADLINE_MS;
        String detected = null;
        String providerUsed = null;
        int done = 0;
        int bestError = ERR_NONE;
        boolean failed = false;
        for (List<Unit> units : all) {
            StringBuilder sb = new StringBuilder();
            for (Unit u : units) {
                if (cancelled(id)) throw new Cancelled();
                String out;
                if (u.keep) {
                    out = u.text;
                } else {
                    if (System.currentTimeMillis() > deadline) return Result.failure(ERR_TIMEOUT);
                    TranslationProvider.Out o;
                    int[] err = new int[1];
                    String[] prov = new String[1];
                    o = chunk(u.text, u.lang, target, docHash, page, parentheses, id, err, prov);
                    if (o == null) {
                        bestError = err[0];
                        failed = true;
                        break;
                    }
                    out = o.text;
                    if (detected == null && o.source != null) detected = o.source;
                    if (providerUsed == null || prov[0] != null) providerUsed = prov[0];
                    done++;
                    final int d = done;
                    final int w = work;
                    if (progress != null) {
                        main.post(() -> {
                            if (shut || latest.get() != id) return;
                            progress.onProgress(d, w);
                        });
                    }
                }
                if (sb.length() > 0) sb.append(' ');
                sb.append(out);
            }
            if (failed) break;
            parts.add(sb.toString());
        }
        if (failed) return Result.failure(bestError == ERR_NONE ? ERR_GENERIC : bestError);
        String src = detected;
        if (src == null) {
            String g = OcrText.guessLang(join(input));
            src = g.length() == 2 ? g : null;
        }
        return new Result(join(parts), src, ERR_NONE, truncated, false, providerUsed, input, parts);
    }

    private static String join(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(p);
        }
        return sb.toString();
    }

    private TranslationProvider.Out chunk(String text, String lang, String target, String docHash, int page,
                                          boolean parentheses, int id, int[] err, String[] prov) throws Cancelled {
        final TranslationProvider.Control control = () -> cancelled(id);
        List<TranslationProvider> chain = chain();
        for (TranslationProvider p : chain) {
            String key = TranslationCache.key(docHash, page, text, target, p.id(), parentheses);
            String[] hit = TranslationCache.get(ctx, key);
            if (hit != null) {
                prov[0] = p.id();
                return new TranslationProvider.Out(hit[0], hit[1].isEmpty() ? lang : hit[1]);
            }
        }
        int online_err = ERR_NONE;
        int other_err = ERR_NONE;
        for (TranslationProvider p : chain) {
            if (cancelled(id)) throw new Cancelled();
            String src = lang;
            if (!p.usable(ctx, src, target)) continue;
            try {
                TermProtector.Guard g = TermProtector.protect(ctx, text, lang, target, parentheses);
                TranslationProvider.Out o = p.translate(g.text, lang, target, control);
                String restored = g.empty() ? o.text : g.restore(o.text);
                if (restored == null) {
                    o = p.translate(text, lang, target, control);
                    restored = o.text;
                }
                String source = o.source == null ? lang : o.source;
                String key = TranslationCache.key(docHash, page, text, target, p.id(), parentheses);
                TranslationCache.put(ctx, key, restored, source);
                prov[0] = p.id();
                return new TranslationProvider.Out(restored, source);
            } catch (TranslationProvider.Failure f) {
                if (cancelled(id)) throw new Cancelled();
                if (p.online()) online_err = f.code;
                else other_err = f.code;
            }
        }
        err[0] = online_err != ERR_NONE ? online_err : (other_err != ERR_NONE ? other_err : ERR_GENERIC);
        return null;
    }

    private DictResult lookup(String word, String target, boolean forceOnline, int id) throws Cancelled {
        if (word.isEmpty()) return new DictResult(null, null, null, null, false, false, ERR_GENERIC);
        String tbase = base(target);
        String lang = detect(word);
        if (lang.equals("other") || lang.equals("und")) {
            String idl = MlKitLangId.identify(word);
            if (!idl.equals("und")) lang = base(idl);
        }
        if (lang.equals(tbase)) return new DictResult(word, lang, null, null, false, true, ERR_NONE);
        boolean consent = OnlineConsent.granted(ctx);
        boolean onlineFirst = consent && (forceOnline || OcrSettings.providerOrder(ctx) == OcrSettings.PROVIDER_ONLINE_FIRST);
        int err = ERR_NONE;
        if (onlineFirst) {
            try {
                TranslationProvider.Dict d = online.dictionary(word, lang, target);
                return new DictResult(d.main, d.source == null ? lang : d.source, d.alternatives, d.definitions, true, false, ERR_NONE);
            } catch (TranslationProvider.Failure f) {
                err = f.code;
                if (cancelled(id)) throw new Cancelled();
            }
        }
        DictResult off = offlineLookup(word, lang, target, id);
        if (off != null) return off;
        if (!onlineFirst && consent) {
            try {
                TranslationProvider.Dict d = online.dictionary(word, lang, target);
                return new DictResult(d.main, d.source == null ? lang : d.source, d.alternatives, d.definitions, true, false, ERR_NONE);
            } catch (TranslationProvider.Failure f) {
                err = f.code;
                if (cancelled(id)) throw new Cancelled();
            }
        }
        return new DictResult(null, lang, null, null, false, false, err == ERR_NONE ? ERR_GENERIC : err);
    }

    private DictResult offlineLookup(String word, String lang, String target, int id) throws Cancelled {
        String g = TermProtector.lookup(ctx, word, lang, target);
        if (g != null && !g.isEmpty()) {
            return new DictResult(g, lang, Collections.emptyList(), Collections.emptyList(), false, false, ERR_NONE);
        }
        if (offline.usable(ctx, lang, target)) {
            try {
                TranslationProvider.Out o = offline.translate(word, lang, target, () -> cancelled(id));
                return new DictResult(o.text, lang, Collections.emptyList(), Collections.emptyList(), false, false, ERR_NONE);
            } catch (TranslationProvider.Failure f) {
                if (cancelled(id)) throw new Cancelled();
            }
        }
        return null;
    }
}
