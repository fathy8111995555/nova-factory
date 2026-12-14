package com.builder.htmlapp;
import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import org.json.JSONArray;
import org.json.JSONObject;
public class WaListener extends NotificationListenerService {
    private static WaListener inst;
    @Override public void onListenerConnected() { inst = this; }
    @Override public void onListenerDisconnected() { if (inst == this) { inst = null; } }
    public static boolean connected() { return inst != null; }
    /* On demand only: reads the notifications currently showing, WhatsApp packages only. Nothing is stored. */
    public static String readWhatsApp() {
        WaListener s = inst;
        if (s == null) { return "NOT_CONNECTED"; }
        JSONArray out = new JSONArray();
        try {
            StatusBarNotification[] all = s.getActiveNotifications();
            for (StatusBarNotification sbn : all) {
                String p = sbn.getPackageName();
                if (!"com.whatsapp".equals(p) && !"com.whatsapp.w4b".equals(p)) { continue; }
                Notification n = sbn.getNotification();
                if (n == null || n.extras == null) { continue; }
                Bundle e = n.extras;
                CharSequence t = e.getCharSequence(Notification.EXTRA_TITLE);
                CharSequence x = e.getCharSequence(Notification.EXTRA_BIG_TEXT);
                if (x == null) { x = e.getCharSequence(Notification.EXTRA_TEXT); }
                CharSequence[] lines = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
                JSONObject o = new JSONObject();
                o.put("from", t == null ? "" : t.toString());
                o.put("text", x == null ? "" : x.toString());
                if (lines != null) {
                    JSONArray la = new JSONArray();
                    for (CharSequence l : lines) { if (l != null) { la.put(l.toString()); } }
                    o.put("lines", la);
                }
                o.put("time", sbn.getPostTime());
                out.put(o);
            }
        } catch (Exception ex) { return "ERROR"; }
        return out.toString();
    }
}
