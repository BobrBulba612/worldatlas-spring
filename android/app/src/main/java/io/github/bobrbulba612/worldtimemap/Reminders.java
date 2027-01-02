package io.github.bobrbulba612.worldtimemap;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.TimeZone;

/** Напоминания уведомлениями: будильник на ближайшее, после срабатывания — на следующее. */
public class Reminders extends BroadcastReceiver {
    private static final String ALARM = "io.github.bobrbulba612.worldtimemap.REMIND";
    private static final String CHANNEL = "reminders";
    private static final String[] DAYS = {"sun", "mon", "tue", "wed", "thu", "fri", "sat"};

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("reminders", Context.MODE_PRIVATE);
    }

    static void save(Context context, String json) {
        prefs(context).edit().putString("list", json).apply();
        schedule(context, System.currentTimeMillis());
    }

    private static JSONArray list(Context context) {
        try {
            return new JSONArray(prefs(context).getString("list", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    /** Ближайшее срабатывание позже after или 0. */
    private static long next(JSONObject reminder, long after) {
        try {
            String zone = CityWidget.zoneId(reminder.getString("zone"));
            if (zone.startsWith("+") || zone.startsWith("-")) zone = "GMT" + zone;
            String[] time = reminder.getString("time").split(":");
            String days = reminder.getJSONArray("days").toString();
            for (int shift = 0; shift <= 8; shift++) {
                Calendar at = Calendar.getInstance(TimeZone.getTimeZone(zone));
                at.setTimeInMillis(after);
                at.add(Calendar.DAY_OF_MONTH, shift);
                at.set(Calendar.HOUR_OF_DAY, Integer.parseInt(time[0]));
                at.set(Calendar.MINUTE, Integer.parseInt(time[1]));
                at.set(Calendar.SECOND, 0);
                at.set(Calendar.MILLISECOND, 0);
                if (at.getTimeInMillis() > after && days.contains(DAYS[at.get(Calendar.DAY_OF_WEEK) - 1])) {
                    return at.getTimeInMillis();
                }
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    private static void schedule(Context context, long after) {
        long due = 0;
        JSONArray list = list(context);
        for (int i = 0; i < list.length(); i++) {
            long at = next(list.optJSONObject(i), after);
            if (at > 0 && (due == 0 || at < due)) due = at;
        }
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        PendingIntent intent = PendingIntent.getBroadcast(context, 0,
            new Intent(context, Reminders.class).setAction(ALARM).putExtra("due", due),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarms.cancel(intent);
        if (due == 0) return;
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, intent);
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, intent);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        long now = System.currentTimeMillis();
        long due = intent.getLongExtra("due", 0);
        if (ALARM.equals(intent.getAction()) && due > 0) {
            JSONArray list = list(context);
            for (int i = 0; i < list.length(); i++) {
                JSONObject reminder = list.optJSONObject(i);
                if (next(reminder, due - 1) == due) show(context, i, reminder.optString("text"));
            }
            schedule(context, Math.max(now, due));
        } else {
            schedule(context, now);
        }
    }

    private void show(Context context, int id, String text) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Напоминания / Reminders",
                NotificationManager.IMPORTANCE_HIGH));
            builder = new Notification.Builder(context, CHANNEL);
        } else {
            builder = new Notification.Builder(context).setDefaults(Notification.DEFAULT_ALL);
        }
        builder.setSmallIcon(R.drawable.icon).setContentTitle("⏰ WorldTimeMap").setContentText(text)
            .setStyle(new Notification.BigTextStyle().bigText(text)).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE));
        manager.notify(id, builder.build());
    }
}
