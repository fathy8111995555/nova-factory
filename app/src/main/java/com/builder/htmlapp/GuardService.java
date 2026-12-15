package com.builder.htmlapp;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;

public class GuardService extends Service {
    private static final String CHANNEL = "guard";
    private static final long INTERVAL = 30L * 60L * 1000L;
    private Handler h;
    private final Runnable tick = new Runnable() {
        public void run() {
            scan();
            if (h != null) { h.postDelayed(this, INTERVAL); }
        }
    };
    private static final String[] RISKY = {
        "android.permission.BIND_ACCESSIBILITY_SERVICE",
        "android.permission.READ_SMS",
        "android.permission.SYSTEM_ALERT_WINDOW",
        "android.permission.RECORD_AUDIO",
        "android.permission.CAMERA",
        "android.permission.READ_CONTACTS",
        "android.permission.READ_CALL_LOG",
        "android.permission.WRITE_SETTINGS",
        "android.permission.REQUEST_INSTALL_PACKAGES",
        "android.permission.READ_LOGS",
        "android.permission.BIND_DEVICE_ADMIN"
    };

    private SharedPreferences prefs() { return getSharedPreferences("guard", 0); }

    public IBinder onBind(Intent i) { return null; }

    public int onStartCommand(Intent i, int flags, int startId) {
        prefs().edit().putBoolean("on", true).apply();
        startForeground(1001, notif(1001, "Nova - \u0627\u0644\u062d\u0627\u0631\u0633", "\u0628\u064a\u0631\u0627\u0642\u0628 \u0623\u064a \u062a\u0637\u0628\u064a\u0642 \u062c\u062f\u064a\u062f \u0628\u064a\u0646\u0632\u0644 \u0639\u0644\u0649 \u0627\u0644\u0645\u0648\u0628\u0627\u064a\u0644", false));
        if (h == null) { h = new Handler(); }
        h.removeCallbacks(tick);
        if (!prefs().contains("pkgs")) { snapshot(); }
        h.postDelayed(tick, 120000);
        return START_STICKY;
    }

    public void onDestroy() {
        prefs().edit().putBoolean("on", false).apply();
        if (h != null) { h.removeCallbacks(tick); }
        super.onDestroy();
    }

    private void snapshot() {
        try {
            PackageManager pm = getPackageManager();
            java.util.List<PackageInfo> pkgs = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
            java.util.HashSet<String> cur = new java.util.HashSet<String>();
            for (PackageInfo pi : pkgs) { cur.add(pi.packageName); }
            prefs().edit().putStringSet("pkgs", cur).apply();
        } catch (Exception ignored) {}
    }

    private void scan() {
        try {
            PackageManager pm = getPackageManager();
            java.util.List<PackageInfo> pkgs = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
            java.util.Set<String> old = prefs().getStringSet("pkgs", new java.util.HashSet<String>());
            java.util.HashSet<String> cur = new java.util.HashSet<String>();
            StringBuilder news = new StringBuilder();
            for (PackageInfo pi : pkgs) {
                String pkg = pi.packageName;
                cur.add(pkg);
                if (pkg.equals(getPackageName()) || old.contains(pkg)) { continue; }
                boolean system = pi.applicationInfo != null && (pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                String label;
                try { label = String.valueOf(pm.getApplicationLabel(pi.applicationInfo)); }
                catch (Exception e) { label = pkg; }
                String risky = riskyOf(pi);
                if (news.length() < 700) {
                    news.append(label).append(" (").append(pkg).append(")");
                    if (system) { news.append(" [system]"); }
                    if (risky.length() > 0) { news.append(" - ").append(risky); }
                    news.append("\n");
                }
            }
            if (news.length() > 0) {
                notif(1002, "\u062a\u0637\u0628\u064a\u0642 \u062c\u062f\u064a\u062f \u0627\u062a\u0633\u0637\u0628", news.toString().trim(), true);
            }
            prefs().edit().putStringSet("pkgs", cur).apply();
        } catch (Exception ignored) {}
    }

    private String riskyOf(PackageInfo pi) {
        if (pi.requestedPermissions == null) { return ""; }
        StringBuilder out = new StringBuilder();
        for (String p : pi.requestedPermissions) {
            for (String r : RISKY) {
                if (r.equals(p)) {
                    if (out.length() > 0) { out.append(", "); }
                    out.append(p.substring(p.lastIndexOf('.') + 1));
                }
            }
        }
        if (out.length() == 0) { return ""; }
        return "\u0635\u0644\u0627\u062d\u064a\u0627\u062a \u062d\u0633\u0627\u0633\u0629: " + out.toString();
    }

    private Notification notif(int id, String title, String body, boolean alert) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "\u0627\u0644\u062d\u0627\u0631\u0633", alert ? NotificationManager.IMPORTANCE_HIGH : NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL)
            : new Notification.Builder(this);
        b.setContentTitle(title)
         .setContentText(body.length() > 60 ? body.substring(0, 60) + "..." : body)
         .setStyle(new Notification.BigTextStyle().bigText(body))
         .setSmallIcon(android.R.drawable.ic_dialog_info)
         .setContentIntent(pi)
         .setOngoing(!alert)
         .setAutoCancel(alert);
        Notification n = b.build();
        if (alert) { nm.notify(id, n); }
        return n;
    }
}
