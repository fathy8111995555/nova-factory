import java.util.LinkedHashMap;
import java.util.Map;

import org.json.JSONObject;

import com.builder.htmlapp.ArzStatus;

/**
 * Parses the voice status document the way the page does, and refuses the shapes that broke it.
 *
 * This is a real parse with a real JSON parser, not a regex: a document that the page cannot read
 * fails here, before an APK is built.
 */
public final class StatusJsonCheck {

    public static void main(String[] args) throws Exception {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("native", Boolean.TRUE);
        m.put("have", Boolean.TRUE);
        m.put("ready", Boolean.FALSE);
        m.put("speaking", Boolean.FALSE);
        m.put("downloading", Boolean.FALSE);
        m.put("dlDone", Long.valueOf(0L));
        m.put("dlTotal", Long.valueOf(27285164L));
        m.put("voice", Integer.valueOf(1));
        m.put("initMs", Long.valueOf(-1L));
        m.put("pos", Integer.valueOf(0));
        m.put("vol", Integer.valueOf(-1));
        m.put("volMax", Float.valueOf(1.0f));
        m.put("peak", Float.valueOf(0.25f));
        m.put("msg", "قال \"إيه\" وشرطة \\ عادية");
        m.put("err", "");
        m.put("phase", "idle");
        m.put("gen", Integer.valueOf(3));
        m.put("phaseRun", Integer.valueOf(2));
        m.put("busyMs", Long.valueOf(0L));
        m.put("table", "eg_table.tsv.gz");

        JSONObject o = new JSONObject(ArzStatus.json(m));
        expect(o.getBoolean("native"), "native is boolean true");
        expect(o.getBoolean("have"), "have is boolean true");
        expect(!o.getBoolean("ready"), "ready is boolean false");
        expect(o.getInt("vol") == -1, "vol is the number -1");
        expect(o.getLong("dlTotal") == 27285164L, "dlTotal keeps its value");
        expect(Math.abs(o.getDouble("peak") - 0.25) < 1e-9, "peak is a number");
        expect(o.getString("msg").indexOf('"') >= 0, "quotes survive the round trip");
        expect(o.getString("msg").indexOf('\\') >= 0, "backslashes survive the round trip");
        expect("idle".equals(o.getString("phase")), "phase is a string");

        /* Poison: NaN, Infinity and a float-typed integer must still produce a readable document. */
        Map<String, Object> bad = new LinkedHashMap<String, Object>();
        bad.put("peak", Float.valueOf(Float.NaN));
        bad.put("vol", Float.valueOf(Float.POSITIVE_INFINITY));
        bad.put("pos", Integer.valueOf(-1));
        String badText = ArzStatus.json(bad);
        JSONObject o2 = new JSONObject(badText);
        expect(o2.getDouble("peak") == -1.0, "NaN becomes -1");
        expect(o2.getDouble("vol") == -1.0, "Infinity becomes -1");

        /* The exact bug that shipped: a Java float suffix inside the document. */
        if (badText.matches(".*:\\s*-?[0-9]+f.*")) {
            throw new AssertionError("a float suffix leaked into the document: " + badText);
        }

        System.out.println("STATUS_JSON_CHECK_OK " + badText);
    }

    private static void expect(boolean ok, String what) {
        if (!ok) { throw new AssertionError("status json: " + what); }
    }
}
