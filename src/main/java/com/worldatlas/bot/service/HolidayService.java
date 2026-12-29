package com.worldatlas.bot.service;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.time.LocalDate;

@Service
public class HolidayService {
    private static final Logger log = LoggerFactory.getLogger(HolidayService.class);
    
    private final RestTemplate restTemplate;
    
    private final Map<String, List<Map<String, Object>>> yearCache = new java.util.concurrent.ConcurrentHashMap<>();
    
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> yearHolidays(int year, String countryCode) {
        String key = year + "/" + countryCode;
        List<Map<String, Object>> cached = yearCache.get(key);
        if (cached != null) return cached;
        List<Map<String, Object>> holidays = restTemplate.getForObject(
            "https://date.nager.at/api/v3/PublicHolidays/" + key, List.class);
        // пустой ответ (нет такой страны) тоже запоминаем, чтобы не спрашивать снова
        if (holidays == null) holidays = List.of();
        yearCache.put(key, holidays);
        return holidays;
    }
    
    public HolidayService() {
        this.restTemplate = new RestTemplate();
        org.springframework.http.client.SimpleClientHttpRequestFactory factory = 
            new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);  // 3 секунды
        factory.setReadTimeout(3000);     // 3 секунды
        this.restTemplate.setRequestFactory(factory);
    }
    
    /**
     * Получает праздники для страны на текущий день
     * Использует бесплатный API: https://www.nager.at/api/v3/PublicHolidays
     */
    public List<Map<String, Object>> getTodayHolidays(String countryCode, LocalDate date) {
        try {
            // дата — та, что сейчас в городе, а не на сервере
            int year = date.getYear();
            List<Map<String, Object>> holidays = yearHolidays(year, countryCode);
            
            if (holidays == null) return List.of();
            
            // Фильтруем праздники на сегодня
            String today = date.toString();
            return holidays.stream()
                .filter(h -> today.equals(h.get("date")))
                .toList();
        } catch (Exception e) {
            log.warn("Error fetching holidays for {}: {}", countryCode, e.getMessage());
            return List.of();
        }
    }
    
    /**
     * Получает следующий ближайший праздник
     */
    public Map<String, Object> getNextHoliday(String countryCode) {
        try {
            int year = LocalDate.now().getYear();
            List<Map<String, Object>> holidays = yearHolidays(year, countryCode);
            
            if (holidays == null || holidays.isEmpty()) return null;
            
            String today = LocalDate.now().toString();
            return holidays.stream()
                .filter(h -> ((String) h.get("date")).compareTo(today) > 0)
                .findFirst()
                .orElse(null);
        } catch (Exception e) {
            log.warn("Error fetching next holiday for {}: {}", countryCode, e.getMessage());
            return null;
        }
    }
}
