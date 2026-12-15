package com.builder.htmlapp;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
public class NovaWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) {
            try {
                RemoteViews rv = new RemoteViews(c.getPackageName(), c.getResources().getIdentifier("nova_widget", "layout", c.getPackageName()));
                Intent li = new Intent(c, MainActivity.class);
                li.putExtra("quicktalk", true);
                li.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                android.app.PendingIntent pi = android.app.PendingIntent.getActivity(c, 7005, li, android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE);
                rv.setOnClickPendingIntent(c.getResources().getIdentifier("nova_widget_btn", "id", c.getPackageName()), pi);
                m.updateAppWidget(id, rv);
            } catch (Exception ignored) {}
        }
    }
}
