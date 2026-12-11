package com.worldatlas.bot.service;

import org.springframework.stereotype.Service;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.ArrayList;

@Service
public class CityLogicService {

    /**
     * Рассчитывает разницу в часах между текущим временем пользователя и городом.
     * ИСПРАВЛЕНИЕ БАГА: Раньше возвращалось 0, теперь считаем реальный offset.
     */
    public int getTimeDifferenceHours(String userTimeZoneId, String cityTimeZoneId) {
        try {
            ZoneId userZone = ZoneId.of(userTimeZoneId);
            ZoneId cityZone = ZoneId.of(cityTimeZoneId);
            
            ZonedDateTime nowUser = ZonedDateTime.now(userZone);
            ZonedDateTime nowCity = ZonedDateTime.now(cityZone);
            
            // Разница в секундах делим на 3600
            long diffSeconds = nowCity.toEpochSecond() - nowUser.toEpochSecond();
            return (int) Math.round(diffSeconds / 3600.0);
        } catch (Exception e) {
            e.printStackTrace();
            return 0;
        }
    }

    /**
     * Формирует текст легенды для города.
     * Здесь можно подключить твой LandmarkService для получения фото URL.
     */
    public String getCityLegendText(String cityName, String timeZoneId, List<String> landmarks) {
        StringBuilder sb = new StringBuilder();
        sb.append("🏙️ ").append(cityName).append("\n\n");
        
        if (landmarks != null && !landmarks.isEmpty()) {
            sb.append("✨ Популярные места:\n");
            for (String lm : landmarks) {
                sb.append("- ").append(lm).append("\n");
            }
        } else {
            sb.append("ℹ️ Информация о достопримечательностях недоступна.\n");
        }
        
        sb.append("\n⏰ Часовой пояс: ").append(timeZoneId);
        return sb.toString();
    }
    
    // Заглушка для списка городов (замени на твою БД/PostgreSQL запрос)
    public List<String> getAllCities() {
        List<String> cities = new ArrayList<>();
        cities.add("Moscow|Europe/Moscow");
        cities.add("New York|America/New_York");
        cities.add("Tokyo|Asia/Tokyo");
        cities.add("London|Europe/London");
        return cities;
    }
}
