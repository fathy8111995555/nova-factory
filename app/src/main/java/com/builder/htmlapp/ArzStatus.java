package com.builder.htmlapp;

import java.util.Map;

/**
 * Builds the voice status document from plain values, so its shape can be tested off the device.
 *
 * Why this exists: the status string used to be concatenated by hand, and one float suffix ended up
 * inside a string literal ("vol":-1f). The page's JSON.parse then threw on every poll and the voice
 * panel read "not downloaded" while the engine was fine. Numbers are formatted here, never pasted.
 */
public final class ArzStatus {

    private ArzStatus() { }

    /** A JSON object with the given keys, in order. Strings are escaped; numbers are formatted. */
    public static String json(Map<String, Object> kv) {
        StringBuilder b = new StringBuilder(256);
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
                if (Double.isNaN(d) || Double.isInfinite(d)) {
                    b.append("-1");
                } else if (d == Math.rint(d) && Math.abs(d) < 1e15) {
                    b.append(Long.toString((long) d));
                } else {
                    b.append(Double.toString(d));
                }
            } else {
                b.append('"').append(esc(String.valueOf(v))).append('"');
            }
        }
        return b.append('}').toString();
    }

    /** Same escaping the page always got: quotes, backslashes, control and non-ASCII characters. */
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
