package com.builder.htmlapp;

import java.util.Map;

/**
 * The speech status document: what the engine bound to, or why it could not.
 *
 * Pure Java on purpose. It is the one place the status shape is built, and CI parses it with a real
 * JSON parser before an APK is built, so the page can never again show a state the engine is not in.
 */
public final class SpeechStatus {

    private SpeechStatus() { }

    /** {"ready":bool,"lang":"ar-EG","voice":"...","reason":"..."} */
    public static String describe(boolean ready, String lang, String voice, String reason) {
        java.util.LinkedHashMap<String, Object> m = new java.util.LinkedHashMap<String, Object>();
        m.put("ready", Boolean.valueOf(ready));
        m.put("lang", lang == null ? "" : lang);
        m.put("voice", voice == null ? "" : voice);
        m.put("reason", reason == null ? "" : reason);
        return json(m);
    }

    /** The line the settings screen shows, in words the owner reads. */
    public static String line(boolean ready, String lang, String voice, String reason) {
        if (!ready) { return reason == null || reason.isEmpty() ? "الصوت مش جاهز" : reason; }
        String l = lang == null ? "" : lang;
        String v = voice == null ? "" : voice;
        if (l.toLowerCase().startsWith("ar")) {
            return "الصوت شغال: " + l + (v.isEmpty() ? "" : " (" + v + ")");
        }
        return "مفيش صوت عربي على الجهاز، بنتكلم بـ " + l;
    }

    static String json(Map<String, Object> kv) {
        StringBuilder b = new StringBuilder(128);
        b.append('{');
        boolean first = true;
        for (Map.Entry<String, Object> e : kv.entrySet()) {
            if (!first) { b.append(','); }
            first = false;
            b.append('"').append(e.getKey()).append("\":");
            Object v = e.getValue();
            if (v == null) {
                b.append("null");
            } else if (v instanceof Boolean) {
                b.append(((Boolean) v).booleanValue() ? "true" : "false");
            } else if (v instanceof Integer || v instanceof Long) {
                b.append(v.toString());
            } else if (v instanceof Float || v instanceof Double) {
                double d = ((Number) v).doubleValue();
                if (Double.isNaN(d) || Double.isInfinite(d)) { b.append("-1"); }
                else if (d == Math.rint(d) && Math.abs(d) < 1e15) { b.append(Long.toString((long) d)); }
                else { b.append(Double.toString(d)); }
            } else {
                b.append('"').append(esc(String.valueOf(v))).append('"');
            }
        }
        return b.append('}').toString();
    }

    static String esc(String s) {
        if (s == null) { return ""; }
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') { b.append('\\').append(c); }
            else if (c < 32) { b.append(' '); }
            else if (c > 126) { b.append(String.format("\\u%04x", (int) c)); }
            else { b.append(c); }
        }
        return b.toString();
    }
}
