package com.worldatlas.bot.service;

import com.worldatlas.bot.entity.City;
import com.worldatlas.bot.repository.CityRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

@Service
public class GeoService {
    
    private static final Logger log = LoggerFactory.getLogger(GeoService.class);
    
    @Value("${openweathermap.api.key:}")
    private String apiKey;
    
    private final CityRepository cityRepository;
    private final HttpClient httpClient;
    
    public GeoService(CityRepository cityRepository) {
        this.cityRepository = cityRepository;
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    }
    
    /**
     * Ищет город через OpenWeatherMap Geo API
     * Возвращает список найденных городов
     */
    @Cacheable(value = "geoSearch", key = "#query.toLowerCase()")
    public List<City> searchCitiesOnline(String query) {
        if (query == null || query.length() < 2 || apiKey == null || apiKey.isEmpty()) {
            return List.of();
        }
        
        try {
            String encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8);
            String url = String.format(
                "https://api.openweathermap.org/geo/1.0/direct?q=%s&limit=5&appid=%s",
                encodedQuery, apiKey
            );
            
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
            
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            
            if (response.statusCode() != 200) {
                log.warn("Geo API returned status: {}", response.statusCode());
                return List.of();
            }
            
            return parseGeoResponse(response.body());
        } catch (Exception e) {
            log.error("Geo search failed for '{}': {}", query, e.getMessage());
            return List.of();
        }
    }
    
    private List<City> parseGeoResponse(String json) {
        List<City> cities = new ArrayList<>();
        
        try {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            List<Map<String, Object>> results = mapper.readValue(json, 
                mapper.getTypeFactory().constructCollectionType(List.class, Map.class));
            
            for (Map<String, Object> result : results) {
                City city = new City();
                String name = (String) result.get("name");
                String country = (String) result.get("country");
                Double lat = ((Number) result.get("lat")).doubleValue();
                Double lon = ((Number) result.get("lon")).doubleValue();
                
                // Получаем часовой пояс из координат
                String timezone = getTimezoneFromCoords(lat, lon);
                
                city.setName(name.toLowerCase());
                city.setCountry(country);
                city.setTimezone(timezone);
                
                cities.add(city);
            }
        } catch (Exception e) {
            log.error("Failed to parse geo response: {}", e.getMessage());
        }
        
        return cities;
    }
    
    private String getTimezoneFromCoords(double lat, double lon) {
        try {
            // Используем бесплатный API для получения часового пояса
            // Locale.US: в русской локали %f ставит запятую и адрес ломается
            String url = String.format(Locale.US,
                "https://timeapi.io/api/Time/current/coordinate?latitude=%f&longitude=%f",
                lat, lon
            );
            
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
            
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            
            if (response.statusCode() == 200) {
                com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                Map<String, Object> data = mapper.readValue(response.body(), Map.class);
                String timeZone = (String) data.get("timeZone");
                if (timeZone != null && !timeZone.isEmpty()) {
                    return timeZone;
                }
            }
        } catch (Exception e) {
            log.debug("Failed to get timezone for {},{}: {}", lat, lon, e.getMessage());
        }
        
        // Fallback: вычисляем примерный часовой пояс по долготе
        int offsetHours = (int) Math.round(lon / 15.0);
        return String.format("Etc/GMT%+d", -offsetHours);
    }
    
    /** Пояс в точке карты в понятном человеку виде: Asia/Novosibirsk или UTC+7. */
    @Cacheable(value = "geoSearch", key = "'zone:' + #lat + ',' + #lon", unless = "#result.startsWith('UTC')")
    public String zoneAt(double lat, double lon) {
        String zone = getTimezoneFromCoords(lat, lon);
        if (!zone.startsWith("Etc/GMT")) return zone;
        // у Etc/GMT знак обратный, людям показываем обычный UTC+N
        int hours = java.time.ZoneId.of(zone).getRules().getOffset(java.time.Instant.EPOCH).getTotalSeconds() / 3600;
        return hours == 0 ? "UTC" : String.format("UTC%+d", hours);
    }

    /** Ближайший населённый пункт к точке; если его нет, сами координаты. */
    @Cacheable(value = "geoSearch", key = "'name:' + #lat + ',' + #lon + ':' + #lang", unless = "#result.contains(', ')")
    public String placeNameAt(double lat, double lon, String lang) {
        String coordinates = String.format(Locale.US, "%.2f, %.2f", lat, lon);
        if (apiKey == null || apiKey.isEmpty()) return coordinates;
        try {
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(String.format(Locale.US,
                    "https://api.openweathermap.org/geo/1.0/reverse?lat=%f&lon=%f&limit=1&appid=%s", lat, lon, apiKey)))
                .timeout(Duration.ofSeconds(5))
                .GET().build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return coordinates;
            com.fasterxml.jackson.databind.JsonNode place =
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(response.body()).path(0);
            String name = place.path("local_names").path(lang).asText(place.path("name").asText(""));
            name = name.replace("|", " ").replace("<", "").replace(">", "").trim();
            return name.isEmpty() || name.length() > 60 ? coordinates : name;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return coordinates;
        } catch (Exception e) {
            log.warn("Reverse geocoding failed: {}", e.getClass().getSimpleName());
            return coordinates;
        }
    }

    /**
     * Сохраняет найденный город в БД для будущего использования
     */
    public City saveCityIfNotExists(City city) {
        try {
            Optional<City> existing = cityRepository.findById(city.getName());
            if (existing.isPresent()) {
                return existing.get();
            }
            // пояс, посчитанный по долготе, примерный: такой город не запоминаем, спросим ещё раз
            if (city.getTimezone() != null && city.getTimezone().startsWith("Etc/GMT")) return city;
            return cityRepository.save(city);
        } catch (Exception e) {
            log.error("Failed to save city {}: {}", city.getName(), e.getMessage());
            return city;
        }
    }
    
    /** Подсказки мест по началу названия: Open-Meteo, без ключа, сразу с координатами и поясом. */
    @Cacheable(value = "geoSearch", key = "'sug:' + #query.toLowerCase() + ':' + #lang", unless = "#result.isEmpty()")
    public List<Map<String, Object>> suggest(String query, String lang) {
        List<Map<String, Object>> out = new ArrayList<>();
        try {
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://geocoding-api.open-meteo.com/v1/search?count=8&format=json&language="
                    + ("en".equals(lang) ? "en" : "ru") + "&name=" + URLEncoder.encode(query, StandardCharsets.UTF_8)))
                .timeout(Duration.ofSeconds(4))
                .GET().build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return out;
            for (com.fasterxml.jackson.databind.JsonNode p :
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(response.body()).path("results")) {
                String name = p.path("name").asText("");
                String zone = p.path("timezone").asText("");
                if (name.isEmpty() || zone.isEmpty()) continue;
                out.add(Map.of("name", name, "region", p.path("admin1").asText(""), "country", p.path("country").asText(""),
                    "lat", p.path("latitude").asDouble(), "lon", p.path("longitude").asDouble(), "timezone", zone));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("Place suggestions failed: {}", e.getClass().getSimpleName());
        }
        return out;
    }

    public boolean isApiAvailable() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.openweathermap.org/geo/1.0/direct?q=London&limit=1&appid=" + apiKey))
                .timeout(Duration.ofSeconds(3))
                .GET().build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }

}

