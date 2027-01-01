package io.github.bobrbulba612.worldtimemap;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.ListView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Выбор города для нового виджета: сначала избранные из приложения, потом крупные города. */
public class WidgetConfig extends Activity {
    private static final String[][] CITIES = {
        {"Москва", "Europe/Moscow"},
        {"Лондон", "Europe/London"},
        {"Новосибирск", "Asia/Novosibirsk"},
        {"Красноярск", "Asia/Krasnoyarsk"},
        {"Санкт-Петербург", "Europe/Moscow"},
        {"Калининград", "Europe/Kaliningrad"},
        {"Екатеринбург", "Asia/Yekaterinburg"},
        {"Омск", "Asia/Omsk"},
        {"Иркутск", "Asia/Irkutsk"},
        {"Владивосток", "Asia/Vladivostok"},
        {"Алматы", "Asia/Almaty"},
        {"Минск", "Europe/Minsk"},
        {"Берлин", "Europe/Berlin"},
        {"Париж", "Europe/Paris"},
        {"Стамбул", "Europe/Istanbul"},
        {"Дубай", "Asia/Dubai"},
        {"Бангкок", "Asia/Bangkok"},
        {"Пекин", "Asia/Shanghai"},
        {"Токио", "Asia/Tokyo"},
        {"Сидней", "Australia/Sydney"},
        {"Нью-Йорк", "America/New_York"},
        {"Лос-Анджелес", "America/Los_Angeles"},
        {"Сан-Паулу", "America/Sao_Paulo"}
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setResult(RESULT_CANCELED);
        int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish();
            return;
        }
        List<String> names = new ArrayList<>();
        List<String> zones = new ArrayList<>();
        JSONArray favorites = CityWidget.data(this).optJSONArray("cities");
        for (int i = 0; favorites != null && i < favorites.length(); i++) {
            JSONObject city = favorites.optJSONObject(i);
            names.add(city.optString("n"));
            zones.add(CityWidget.zoneId(city.optString("z")));
        }
        for (String[] city : CITIES) {
            if (names.contains(city[0])) continue;
            names.add(city[0]);
            zones.add(city[1]);
        }
        ListView list = new ListView(this);
        list.setFitsSystemWindows(true);
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names));
        list.setOnItemClickListener((parent, view, position, row) -> {
            CityWidget.prefs(this).edit().putString("n" + id, names.get(position)).putString("z" + id, zones.get(position)).apply();
            CityWidget.update(this, AppWidgetManager.getInstance(this), id);
            setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
            finish();
        });
        setContentView(list);
    }
}
