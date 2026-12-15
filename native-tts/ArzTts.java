package com.builder.htmlapp;

import android.app.Activity;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/* Egyptian voice: tiny-voca-neural-egyptian (5.7M params, 24 kHz) driven by the espeak-ng-arz
   fork through the arz_frontend Python layer, which runs under Chaquopy.

   Why Python at all: the front end is 5,997 lines of Egyptian text normalization, lexicon,
   homographs, gender agreement, sandhi and Cairene stress. It costs 1.1 ms per sentence — the
   speed was never the problem — and it is the only thing that makes the output Egyptian rather
   than MSA (measured: 35.7% of the phonemes of a plain sentence differ from raw espeak).

   Why no espeak on the phone: the fork that gives the Egyptian readings is GPL-3.0, so neither
   its library nor its data can ship. What ships is its output: eg_table.tsv.gz, a word -> IPA
   table generated at build time from the books and the UI (247,514 words, 1.68 MB). phonemize.py
   reads that table; words it does not have go through oov_fallback.py. Measured: 45 of 50 book
   sentences are byte-identical to the espeak version, and the ASR round trip stays within 0.9
   WER point of it (moonshine-ar, bar 2), 15 Dec 2026.

   ONNX Runtime is already in the APK (onnxruntime-android, used by the ASR), so the model adds
   no native code — only its 27 MB of weights, downloaded once.

   JS bridge name: ArzTts. Every method returns quickly; the page polls status(). */
public class ArzTts {
    /* The model comes from the model's own repository, pinned to a revision (not a branch), the
       same way NativeTts fetches the Piper voice. The size and the hash were read from the file
       itself, so a truncated or substituted download cannot pass. */
    private static final String REV = "608ae27657690b44f18559a44f68b743e7c5604e";
    private static final String BASE = "https://huggingface.co/oddadmix/tiny-voca-neural-egyptian-code-switching/resolve/" + REV + "/";

    private static final String MODEL = "tiny-voca-neural-egyptian-fp32.onnx";
    private static final long MODEL_SIZE = 27285164L;
    private static final String MODEL_SHA256 = "f3099dc042bfb9c66d0f61802c23e11c0f601102c618a751deb3dee4e8716a64";

    /* The word -> IPA table, built by the CI step (gen_eg_table.py) and packed into the APK. It
       replaces libespeak-ng.so and the whole espeak-ng-data tree: 1.68 MB instead of 17.4 MB,
       and nothing GPL in the app. It is copied out of the assets, not downloaded — a truncated
       copy fails here instead of at the first sentence. */
    /* Either form is accepted: the gzipped table the build generates, or the plain TSV, so a
       build that ships one or the other always works. The name actually found is kept and handed
       to the Python side, which picks its reader by extension. */
    private static final String[] TABLE_NAMES = {"eg_table.tsv.gz", "eg_table.tsv"};
    private static final String TABLE_DEFAULT = "eg_table.tsv.gz";
    /* A truncation floor only. The real check is the entry count the Python side counts when it
       loads the table, which does not depend on which form shipped. */
    private static final long TABLE_MIN = 100000L;

    /* arz_frontend's lexicon and the prebuilt paradigm dump. The dump cannot be generated on the
       phone: it needs tools-arz/paradigms.py and the whole tree, and takes 71 s. */
    private static final String FRONT_ZIP = "arz-front.zip";
    /* arz-front.zip holds exactly these: the lexicon, the dump, and dizione's built data
       (unpacked to front/phonemizer, which is what DIZIONE_DATA points at). */
    private static final String[] FRONT_REQUIRED = {"tools-arz/lexicon/ambiguous.tsv", "cache/arz_frontend", "phonemizer/g2p.npz"};

    private static final String DIR = "arz-voice";
    private static final String STAGING = ".staging";
    private static final String MARKER = ".complete";

    private final Activity act;
    private final WebView web;
    private final File dir;
    private final Object lock = new Object();

    private volatile boolean downloading = false;
    private volatile long dlDone = 0;
    private volatile long dlTotal = MODEL_SIZE;
    private volatile String tableName = null;
    private volatile String msg = "";
    private volatile String err = "";
    private volatile boolean loading = false;
    private volatile boolean ready = false;
    private volatile boolean speaking = false;
    private volatile long initMs = -1;
    private volatile long lastFrontMs = -1;
    private volatile long lastSynthMs = -1;
    private volatile long lastAudioMs = -1;
    private volatile String lastChunk = "";
    private volatile String bench = "";
    private volatile int threads = 4;
    private volatile int voice = 1;          /* 0 = arzcs_male, 1 = arzcs_female (config.json order) */
    private volatile int gen = 0;

    private OrtEnvironment env = null;
    private OrtSession session = null;
    private PyObject pyTts = null;
    private AudioTrack track = null;
    private ExecutorService synth = null;

    public ArzTts(Activity a, WebView w) {
        this.act = a;
        this.web = w;
        this.dir = new File(a.getFilesDir(), DIR);
        if (!dir.exists()) { dir.mkdirs(); }
    }

    /* ── status ─────────────────────────────────────────────────────────── */

    @JavascriptInterface public String status() {
        return "{\"native\":true,\"have\":" + filesOk()
            + ",\"downloading\":" + downloading
            + ",\"dlDone\":" + dlDone + ",\"dlTotal\":" + dlTotal
            + ",\"loading\":" + loading + ",\"ready\":" + ready
            + ",\"speaking\":" + speaking + ",\"voice\":" + voice
            + ",\"initMs\":" + initMs + ",\"frontMs\":" + lastFrontMs
            + ",\"synthMs\":" + lastSynthMs + ",\"audioMs\":" + lastAudioMs
            + ",\"threads\":" + threads
            + ",\"msg\":\"" + esc(msg) + "\",\"err\":\"" + esc(err) + "\""
            + ",\"chunk\":\"" + esc(lastChunk) + "\",\"bench\":\"" + esc(bench) + "\""
            + ",\"table\":\"" + esc(tableName == null ? "" : tableName) + "\"}";
    }

    private static String esc(String s) {
        if (s == null) { return ""; }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') { b.append('\\').append(c); }
            else if (c < 32) { b.append(' '); }
            else if (c > 126) { b.append(String.format("\\u%04x", (int) c)); }
            else { b.append(c); }
        }
        return b.toString();
    }

    private boolean filesOk() {
        if (!new File(dir, MARKER).exists()) { return false; }
        File m = new File(dir, MODEL);
        if (!m.exists() || m.length() != MODEL_SIZE) { return false; }
        if (table().length() < TABLE_MIN) { return false; }
        for (String k : FRONT_REQUIRED) { if (!new File(dir, "front/" + k).exists()) { return false; } }
        return true;
    }

    private File table() {
        if (tableName != null) { return new File(dir, tableName); }
        for (String n : TABLE_NAMES) {
            File f = new File(dir, n);
            if (f.exists()) { tableName = n; return f; }
        }
        return new File(dir, TABLE_DEFAULT);
    }

    /* Which form of the word table this APK actually carries, or null if it carries neither. */
    private String findTableAsset() {
        for (String n : TABLE_NAMES) {
            try { act.getAssets().open(n).close(); return n; }
            catch (Exception ignored) { }
        }
        return null;
    }

    /* ── download ───────────────────────────────────────────────────────── */

    @JavascriptInterface public void ensure() {
        synchronized (lock) {
            if (downloading || loading || ready) { return; }
        }
        if (filesOk()) { init(); return; }
        download();
    }

    @JavascriptInterface public void download() {
        synchronized (lock) {
            if (downloading) { return; }
            downloading = true;
        }
        err = "";
        new Thread(new Runnable() { public void run() {
            try {
                doDownload();
            } catch (Throwable t) {
                err = "download: " + t;
                msg = "download failed";
            } finally {
                downloading = false;
            }
        } }, "arz-dl").start();
    }

    private void doDownload() throws Exception {
        File staging = new File(dir, STAGING);
        delTree(staging);
        if (!staging.mkdirs()) { throw new Exception("cannot create " + staging); }
        dlDone = 0;
        msg = "copying the front end";
        copyAsset(FRONT_ZIP, new File(staging, FRONT_ZIP));
        msg = "unpacking front end";
        unzip(new File(staging, FRONT_ZIP), new File(dir, "front"));
        msg = "copying the word table";
        copyTable();
        msg = "downloading model";
        fetch(MODEL, MODEL_SIZE, staging);
        msg = "unpacking model";
        File m = new File(staging, MODEL);
        File out = new File(dir, MODEL);
        if (out.exists()) { out.delete(); }
        if (!m.renameTo(out)) { throw new Exception("cannot move model into place"); }
        delTree(staging);
        if (!filesOkWithoutMarker()) { throw new Exception("files incomplete after download"); }
        new File(dir, MARKER).createNewFile();
        msg = "files ready";
        init();
    }

    /* arz-front.zip ships inside the APK as well: the build packs it from the same tree the word
       table is generated from, so the ~7 MB was already in the package and downloading a second
       copy was pure waste. The zip is its own check - unzip fails on a corrupt archive and
       FRONT_REQUIRED fails on a missing entry, so no size constant has to be kept in step. */
    private void copyAsset(String name, File out) throws Exception {
        InputStream in = act.getAssets().open(name);
        try {
            out.getParentFile().mkdirs();
            OutputStream o = new FileOutputStream(out);
            try {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) { o.write(buf, 0, n); }
            } finally { o.close(); }
        } finally { in.close(); }
    }

    /* eg_table.tsv.gz ships inside the APK: it is small, it is generated by this build, and it
       must be there before the first sentence. No network, no hash to pin — the APK is the pin. */
    private void copyTable() throws Exception {
        String name = findTableAsset();
        if (name == null) { throw new Exception("no word table in assets, looked for " + java.util.Arrays.toString(TABLE_NAMES)); }
        tableName = name;
        InputStream in = act.getAssets().open(name);
        try {
            File out = table();
            OutputStream o = new FileOutputStream(out);
            try {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) { o.write(buf, 0, n); }
            } finally { o.close(); }
        } finally { in.close(); }
        long sz = table().length();
        if (sz < TABLE_MIN) { throw new Exception("asset " + name + " is truncated (" + sz + " B)"); }
        msg = "word table " + sz + " B (" + name + ")";
    }

    private boolean filesOkWithoutMarker() {
        File m = new File(dir, MODEL);
        if (!m.exists() || m.length() != MODEL_SIZE) { return false; }
        if (table().length() < TABLE_MIN) { return false; }
        for (String k : FRONT_REQUIRED) { if (!new File(dir, "front/" + k).exists()) { return false; } }
        return true;
    }

    private void fetch(String name, long expect, File into) throws Exception {
        File out = new File(into, name);
        if (out.exists() && out.length() == expect) {
            dlDone += expect;
            return;
        }
        File part = new File(into, name + ".part");
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + name).openConnection();
        c.setInstanceFollowRedirects(true);
        c.setConnectTimeout(20000);
        c.setReadTimeout(60000);
        int code = c.getResponseCode();
        if (code != 200) { throw new Exception("http " + code + " for " + name); }
        InputStream in = c.getInputStream();
        OutputStream o = new FileOutputStream(part);
        byte[] buf = new byte[65536];
        int n;
        long done = 0;
        while ((n = in.read(buf)) > 0) {
            o.write(buf, 0, n);
            done += n;
            dlDone += n;
        }
        o.close();
        in.close();
        if (part.length() != expect) { throw new Exception("size mismatch for " + name + ": " + part.length()); }
        if (out.exists()) { out.delete(); }
        if (!part.renameTo(out)) { throw new Exception("rename failed for " + name); }
    }

    private void unzip(File zip, File into) throws Exception {
        InputStream in = new java.io.FileInputStream(zip);
        ZipInputStream zin = new ZipInputStream(in);
        ZipEntry e;
        byte[] buf = new byte[65536];
        String root = into.getCanonicalPath() + File.separator;
        while ((e = zin.getNextEntry()) != null) {
            File f = new File(into, e.getName());
            if (!f.getCanonicalPath().startsWith(root)) { continue; }
            if (e.isDirectory()) { f.mkdirs(); continue; }
            f.getParentFile().mkdirs();
            OutputStream o = new FileOutputStream(f);
            int n;
            while ((n = zin.read(buf)) > 0) { o.write(buf, 0, n); }
            o.close();
        }
        zin.close();
    }

    /* ── load ───────────────────────────────────────────────────────────── */

    @JavascriptInterface public void init() {
        synchronized (lock) {
            if (loading || ready) { return; }
            loading = true;
        }
        err = "";
        new Thread(new Runnable() { public void run() { doInit(); } }, "arz-init").start();
    }

    private void doInit() {
        try {
            if (!filesOk()) { throw new Exception("voice files missing"); }
            if (!matches(new File(dir, MODEL), MODEL_SIZE, MODEL_SHA256)) { throw new Exception("model sha256 mismatch"); }
            msg = "loading";
            long t0 = System.currentTimeMillis();
            int cores = Runtime.getRuntime().availableProcessors();
            threads = cores >= 6 ? 4 : (cores >= 3 ? 3 : 2);

            /* Python: the front end only. Its output is token ids, not audio. */
            if (!Python.isStarted()) { Python.start(new AndroidPlatform(act)); }
            PyObject mod = Python.getInstance().getModule("arz_tts");
            mod.callAttr("init", table().getAbsolutePath(), new File(dir, "front").getAbsolutePath());
            pyTts = mod;

            /* ONNX Runtime: already in the APK for the ASR, so this only opens the model. */
            env = OrtEnvironment.getEnvironment();
            OrtSession.SessionOptions so = new OrtSession.SessionOptions();
            so.setIntraOpNumThreads(threads);
            so.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            session = env.createSession(new File(dir, MODEL).getAbsolutePath(), so);

            /* Say one sentence before claiming ready: an empty model, a broken front end or a
               missing word table all fail here, not in the middle of a reply. */
            float[] probe = synthPart("\u0645\u0631\u062d\u0628\u0627", 1.0f);
            if (probe == null || probe.length == 0) { throw new Exception("selftest made no audio"); }

            initMs = System.currentTimeMillis() - t0;
            ready = true;
            msg = "ready";
        } catch (Throwable t) {
            err = "init: " + t;
            msg = "init failed";
            ready = false;
            releaseEngine();
        } finally {
            loading = false;
        }
    }

    /* ── speak ──────────────────────────────────────────────────────────── */

    @JavascriptInterface public void speak(final String text, final float speed) {
        if (!ready || session == null || pyTts == null) { err = "speak: not ready"; return; }
        err = "";
        final String t = text == null ? "" : text;
        final float sp = (speed < 0.5f || speed > 2.0f) ? 1.0f : speed;
        final int my = ++gen;
        final AtomicBoolean stop = new AtomicBoolean(false);
        executor().execute(new Runnable() { public void run() {
            if (my != gen) { return; }
            doSpeak(t, sp, stop);
        } });
    }

    @JavascriptInterface public void setVoice(int index) {
        voice = (index == 0) ? 0 : 1;
    }

    private ExecutorService executor() {
        synchronized (lock) {
            if (synth == null || synth.isShutdown()) {
                synth = Executors.newSingleThreadExecutor(new ThreadFactory() {
                    public Thread newThread(Runnable r) {
                        Thread t = new Thread(r, "arz-synth");
                        t.setDaemon(true);
                        return t;
                    }
                });
            }
            return synth;
        }
    }

    @JavascriptInterface public void runBench() {
        if (!ready) { bench = "not ready"; return; }
        bench = "running";
        executor().execute(new Runnable() { public void run() {
            try {
                String s = "\u0627\u0644\u0627\u062c\u062a\u0645\u0627\u0639 \u0639\u0644\u0649 Zoom \u0628\u0643\u0631\u0629 \u0627\u0644\u0633\u0627\u0639\u0629 11 \u0627\u0644\u0635\u0628\u062d.";
                String r = "";
                for (int i = 0; i < 2; i++) {
                    long t0 = System.currentTimeMillis();
                    float[] a = synthPart(s, 1.0f);
                    long ms = System.currentTimeMillis() - t0;
                    if (a == null || a.length == 0) { throw new Exception("no audio"); }
                    long au = (long) (a.length * 1000.0 / 24000);
                    r += "run" + (i + 1) + ": " + ms + "ms for " + au + "ms audio (x"
                        + String.format("%.2f", au / (double) Math.max(1, ms)) + " realtime); ";
                }
                bench = r;
            } catch (Throwable e) { bench = "bench failed: " + e; }
        } });
    }

    /* One sentence -> samples. Front end in Python, model in ORT, 24 kHz mono. */
    private float[] synthPart(String text, float speed) throws Exception {
        long t0 = System.currentTimeMillis();
        int[] packed = pyTts.callAttr("tokens", text).toJava(int[].class);
        lastFrontMs = System.currentTimeMillis() - t0;
        if (packed == null || packed.length < 1) { return null; }
        int n = packed[0];
        if (n <= 0 || packed.length < 1 + 2 * n) { return null; }
        long[] ids = new long[n];
        long[] stress = new long[n];
        for (int i = 0; i < n; i++) { ids[i] = packed[1 + i]; stress[i] = packed[1 + n + i]; }

        long t1 = System.currentTimeMillis();
        Map<String, OnnxTensor> in = new HashMap<String, OnnxTensor>();
        in.put("tokens", OnnxTensor.createTensor(env, java.nio.LongBuffer.wrap(ids), new long[] {1, n}));
        in.put("stress", OnnxTensor.createTensor(env, java.nio.LongBuffer.wrap(stress), new long[] {1, n}));
        in.put("voice", OnnxTensor.createTensor(env, java.nio.LongBuffer.wrap(new long[] {voice}), new long[] {1}));
        in.put("speed", OnnxTensor.createTensor(env, java.nio.FloatBuffer.wrap(new float[] {speed}), new long[] {1}));
        try {
            OrtSession.Result r = session.run(in);
            float[][] audio = (float[][]) ((OnnxTensor) r.get(0)).getValue();
            lastSynthMs = System.currentTimeMillis() - t1;
            return audio != null && audio.length > 0 ? audio[0] : null;
        } finally {
            for (OnnxTensor t : in.values()) { try { t.close(); } catch (Throwable ignored) { } }
        }
    }

    private List<String> split(String text) {
        List<String> out = new ArrayList<String>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            cur.append(c);
            boolean end = c == '.' || c == '!' || c == '?' || c == '\n' || c == '\u061f' || c == '\u061b';
            boolean soft = c == ',' || c == '\u060c' || c == ':';
            if (end || (soft && cur.length() > 90) || cur.length() > 160) {
                String s = cur.toString().trim();
                if (s.length() > 0) { out.add(s); }
                cur.setLength(0);
            }
        }
        String s = cur.toString().trim();
        if (s.length() > 0) { out.add(s); }
        return out;
    }

    private void jsCb(final String name) {
        if (web == null) { return; }
        web.post(new Runnable() { public void run() {
            web.evaluateJavascript("window." + name + " && window." + name + "()", null);
        } });
    }

    /* Same shape as NativeTts: a producer synthesizes the next part while this thread plays the
       current one, and the track outlives the utterance so the mixer's tail is never cut. */
    private void doSpeak(final String text, final float speed, final AtomicBoolean stop) {
        synchronized (lock) {
            if (track != null) { try { track.stop(); } catch (Throwable ignored) { } try { track.release(); } catch (Throwable ignored) { } track = null; }
        }
        speaking = true;
        AudioTrack at = null;
        int written = 0;
        final List<String> parts = split(text);
        final ArrayBlockingQueue<Object[]> q = new ArrayBlockingQueue<Object[]>(2);
        final Object[] endMark = new Object[] { Integer.valueOf(-1), null };
        Thread producer = new Thread(new Runnable() { public void run() {
            try {
                for (int i = 0; i < parts.size() && !stop.get(); i++) {
                    String p = parts.get(i);
                    if (p.replaceAll("[\\s\\p{Punct}]", "").length() == 0) { continue; }
                    lastChunk = "chunk " + (i + 1) + "/" + parts.size();
                    float[] a = synthPart(p, speed);
                    if (stop.get()) { break; }
                    q.put(new Object[] { Integer.valueOf(i), a });
                }
            } catch (Throwable t) {
                if (!stop.get()) { err = "speak synth: " + t; }
            } finally {
                try { q.put(endMark); } catch (Throwable ignored) { }
            }
        } }, "arz-producer");
        producer.setDaemon(true);
        producer.start();
        try {
            while (true) {
                Object[] item;
                try { item = q.take(); } catch (InterruptedException ie) { break; }
                if (item == endMark || stop.get()) { break; }
                float[] s = (float[]) item[1];
                if (s == null || s.length == 0) { continue; }
                lastAudioMs = (long) (s.length * 1000.0 / 24000);
                if (at == null) {
                    int minBuf = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                    if (minBuf <= 0) { throw new IllegalStateException("getMinBufferSize=" + minBuf); }
                    int size = Math.max(minBuf, 24000 * 2 * 10);
                    at = new AudioTrack(AudioManager.STREAM_MUSIC, 24000, AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT, size, AudioTrack.MODE_STREAM);
                    synchronized (lock) { track = at; }
                    at.play();
                    jsCb("__onArzStart");
                }
                short[] pcm = new short[s.length];
                for (int k = 0; k < s.length; k++) {
                    float v = s[k];
                    if (v > 1.0f) { v = 1.0f; } else if (v < -1.0f) { v = -1.0f; }
                    pcm[k] = (short) (v * 32767);
                }
                int off = 0;
                while (off < pcm.length && !stop.get()) {
                    int w = at.write(pcm, off, pcm.length - off, AudioTrack.WRITE_BLOCKING);
                    if (w <= 0) { err = "speak: write returned " + w; break; }
                    off += w;
                    written += w;
                }
            }
            if (at != null && !stop.get()) { drain(at, written); }
        } catch (Throwable t) {
            err = "speak: " + t;
        } finally {
            speaking = false;
            jsCb("__onArzDone");
        }
    }

    /* Wait until the mixer has actually played what was written. */
    private void drain(AudioTrack at, int written) throws InterruptedException {
        long end = System.currentTimeMillis() + 60000;
        int last = -1;
        while (System.currentTimeMillis() < end) {
            int pos = at.getPlaybackHeadPosition();
            if (pos >= written) { break; }
            if (pos == last && pos > 0) { break; }
            last = pos;
            Thread.sleep(80);
        }
    }

    @JavascriptInterface public void stop() {
        gen++;
        synchronized (lock) {
            try { if (track != null) { track.pause(); track.flush(); } } catch (Throwable ignored) { }
        }
    }

    @JavascriptInterface public void deleteFiles() {
        stop();
        ready = false;
        releaseEngine();
        delTree(dir);
        dir.mkdirs();
        msg = "deleted";
        dlDone = 0;
    }

    private void releaseEngine() {
        try { if (session != null) { session.close(); } } catch (Throwable ignored) { }
        session = null;
        try { if (env != null) { env.close(); } } catch (Throwable ignored) { }
        env = null;
        pyTts = null;
    }

    private static boolean matches(File f, long size, String sha) {
        if (f == null || !f.isFile() || f.length() != size) { return false; }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            InputStream in = new java.io.FileInputStream(f);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) { md.update(buf, 0, n); }
            in.close();
            StringBuilder b = new StringBuilder();
            for (byte x : md.digest()) { b.append(String.format("%02x", x)); }
            return b.toString().equals(sha);
        } catch (Throwable t) {
            return false;
        }
    }

    private static void delTree(File f) {
        File[] k = f.listFiles();
        if (k != null) { for (File x : k) { delTree(x); } }
        f.delete();
    }
}
