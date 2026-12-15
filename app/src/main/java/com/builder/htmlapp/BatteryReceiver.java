package com.builder.htmlapp;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
public class BatteryReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        try {
            if (i == null || !"android.intent.action.BATTERY_LOW".equals(i.getAction())) { return; }
            android.content.SharedPreferences p = c.getSharedPreferences("nova", 0);
            if (!p.getBoolean("battery", false)) { return; }
            Intent n = new Intent(c, NotificationReceiver.class);
            n.putExtra("id", 7006);
            n.putExtra("title", "\u0627\u0644\u0628\u0637\u0627\u0631\u064a\u0629 \u0636\u0639\u064a\u0641\u0629");
            n.putExtra("body", "\u0627\u0644\u0628\u0637\u0627\u0631\u064a\u0629 \u0642\u0627\u0631\u0628\u062a \u0639\u0644\u0649 \u0627\u0644\u062e\u0644\u0627\u0635\u060c \u0648\u0635\u0651\u0644 \u0627\u0644\u0634\u0627\u062d\u0646");
            n.putExtra("speak", true);
            c.sendBroadcast(n);
        } catch (Exception ignored) {}
    }
}
