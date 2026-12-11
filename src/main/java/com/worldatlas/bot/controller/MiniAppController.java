package com.worldatlas.bot.controller;

import com.worldatlas.bot.service.CityLogicService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/miniprogram")
@RequiredArgsConstructor
public class MiniAppController {

    private final CityLogicService cityLogicService;

    /**
     * GET /cities - Возвращает список городов для отображения в списке
     */
    @GetMapping("/cities")
    public ResponseEntity<List<Map<String, String>>> getCities() {
        // Используем заглушку из сервиса. 
        // TODO: Замени это на реальный запрос к PostgreSQL через Repository
        List<String> rawCities = cityLogicService.getAllCities();
        
        return ResponseEntity.ok(rawCities.stream().map(line -> {
            String[] parts = line.split("\\|");
            Map<String, String> map = new HashMap<>();
            map.put("name", parts[0]);
            map.put("tz", parts[1]);
            map.put("id", parts[0].toLowerCase().replace(" ", "-"));
            return map;
        }).toList());
    }

    /**
     * POST /settings/home-city - Сохраняет домашний город пользователя
     * Ожидает JSON: { "userId": 123, "cityName": "Moscow", "timeZone": "Europe/Moscow" }
     */
    @PostMapping("/settings/home-city")
    public ResponseEntity<Map<String, Object>> saveHomeCity(@RequestBody Map<String, String> payload) {
        Long userId = Long.parseLong(payload.getOrDefault("userId", "0"));
        String cityName = payload.get("cityName");
        String tz = payload.get("timeZone");

        if (userId == 0 || cityName == null || tz == null) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Invalid data"));
        }

        // TODO: Здесь вызов репозитория для сохранения в БД
        System.out.println("Saving Home City for User " + userId + ": " + cityName + " (" + tz + ")");

        return ResponseEntity.ok(Map.of(
            "success", true,
            "message", "Домашний город сохранен!",
            "data", Map.of("city", cityName, "tz", tz)
        ));
    }
    
    /**
     * DELETE /settings/home-city - Удаляет домашний город
     */
    @DeleteMapping("/settings/home-city/{userId}")
    public ResponseEntity<Map<String, Object>> deleteHomeCity(@PathVariable Long userId) {
        // TODO: Логика удаления из БД
        System.out.println("Deleting Home City for User " + userId);
        return ResponseEntity.ok(Map.of("success", true, "message", "Город удален"));
    }
}
