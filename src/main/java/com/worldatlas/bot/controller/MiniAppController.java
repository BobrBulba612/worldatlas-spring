package com.worldatlas.bot.controller;

import com.worldatlas.bot.entity.City;
import com.worldatlas.bot.service.CityService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/miniprogram")
@RequiredArgsConstructor
public class MiniAppController {

    private final CityService cityService;

    @GetMapping("/cities/search")
    public ResponseEntity<List<Map<String, String>>> searchCities(@RequestParam String q) {
        if (q == null || q.trim().isEmpty()) {
            return ResponseEntity.ok(List.of());
        }
        
        // Используем fuzzy search для поддержки английского и русского
        List<City> cities = cityService.searchCitiesFuzzy(q); 
        
        List<Map<String, String>> result = cities.stream().map(c -> Map.of(
            "name", c.getName(),
            "country", c.getCountry() != null ? c.getCountry() : "",
            "tz", c.getTimeZone() != null ? c.getTimeZone() : "UTC",
            "key", c.getKey() != null ? c.getKey() : ""
        )).collect(Collectors.toList());
        
        return ResponseEntity.ok(result);
    }
    
    @GetMapping("/city/info")
    public ResponseEntity<Map<String, Object>> getCityInfo(@RequestParam String key) {
        City city = cityService.findCity(key);
        if (city == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(Map.of(
            "ok", true,
            "name", city.getName(),
            "timezone", city.getTimeZone() != null ? city.getTimeZone() : "UTC",
            "country", city.getCountry() != null ? city.getCountry() : ""
        ));
    }
}
