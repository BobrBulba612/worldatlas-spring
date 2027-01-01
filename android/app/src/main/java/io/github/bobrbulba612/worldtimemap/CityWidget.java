package io.github.bobrbulba612.worldtimemap;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.Calendar;
import java.util.TimeZone;

/** Карточка города на экране телефона. Часы идут сами, фон и разница обновляются раз в полчаса. */
public class CityWidget extends AppWidgetProvider {

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("widgets", Context.MODE_PRIVATE);
    }

    static JSONObject data(Context context) {
        try {
            return new JSONObject(prefs(context).getString("data", "{}"));
        } catch (org.json.JSONException e) {
            return new JSONObject();
        }
    }

    /** «UTC+3» у своих городов Android понимает только как «GMT+3». */
    static String zoneId(String zone) {
        return zone.startsWith("UTC") ? "GMT" + zone.substring(3) : zone;
    }

    private static final String PINNED = "io.github.bobrbulba612.worldtimemap.PINNED";

    /** Просит рабочий стол добавить виджет. false — если он этого не умеет. */
    static boolean requestPin(Context context, String name, String zone) {
        if (android.os.Build.VERSION.SDK_INT < 26) return false;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        if (!manager.isRequestPinAppWidgetSupported()) return false;
        Intent done = new Intent(context, CityWidget.class).setAction(PINNED)
            .putExtra("name", name).putExtra("zone", zoneId(zone));
        // система дописывает в этот intent номер нового виджета, поэтому он изменяемый
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
            | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        return manager.requestPinAppWidget(new ComponentName(context, CityWidget.class), null,
            PendingIntent.getBroadcast(context, (name + zone).hashCode(), done, flags));
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!PINNED.equals(intent.getAction())) {
            super.onReceive(context, intent);
            return;
        }
        int id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return;
        prefs(context).edit().putString("n" + id, intent.getStringExtra("name"))
            .putString("z" + id, intent.getStringExtra("zone")).apply();
        update(context, AppWidgetManager.getInstance(context), id);
    }

    static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (int id : manager.getAppWidgetIds(new ComponentName(context, CityWidget.class))) update(context, manager, id);
    }

    static void update(Context context, AppWidgetManager manager, int id) {
        String name = prefs(context).getString("n" + id, null);
        String zone = prefs(context).getString("z" + id, null);
        if (name == null || zone == null) return;
        JSONObject data = data(context);
        boolean en = "en".equals(data.optString("lang"));
        String home = data.optString("home");
        TimeZone there = TimeZone.getTimeZone(zone);
        TimeZone here = home.isEmpty() ? TimeZone.getDefault() : TimeZone.getTimeZone(zoneId(home));
        long now = System.currentTimeMillis();
        int minutes = (there.getOffset(now) - here.getOffset(now)) / 60000;
        String hours = minutes % 60 == 0 ? String.valueOf(Math.abs(minutes / 60)) : String.valueOf(Math.abs(minutes) / 60.0);
        String diff = minutes == 0 ? (en ? "Same as home" : "Как дома")
            : en ? hours + " h " + (minutes < 0 ? "behind home" : "ahead of home")
                 : "На " + hours.replace('.', ',') + " ч " + (minutes < 0 ? "позади дома" : "впереди дома");
        int hour = Calendar.getInstance(there).get(Calendar.HOUR_OF_DAY);
        boolean dawn = hour >= 5 && hour < 10, day = hour >= 10 && hour < 17, dusk = hour >= 17 && hour < 21;

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.city_widget);
        views.setInt(R.id.card, "setBackgroundResource",
            dawn ? R.drawable.sky_dawn : day ? R.drawable.sky_day : dusk ? R.drawable.sky_dusk : R.drawable.sky_night);
        views.setTextViewText(R.id.city, name);
        views.setTextViewText(R.id.icon, dawn ? "🌅" : day ? "☀️" : dusk ? "🌇" : "🌙");
        views.setString(R.id.clock, "setTimeZone", zone);
        views.setTextViewText(R.id.diff, diff);
        views.setOnClickPendingIntent(R.id.card, PendingIntent.getActivity(context, 0,
            new Intent(context, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(id, views);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) update(context, manager, id);
    }

    @Override
    public void onDeleted(Context context, int[] ids) {
        SharedPreferences.Editor editor = prefs(context).edit();
        for (int id : ids) editor.remove("n" + id).remove("z" + id);
        editor.apply();
    }
}
