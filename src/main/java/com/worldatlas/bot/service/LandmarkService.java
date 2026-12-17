package com.worldatlas.bot.service;

import org.springframework.stereotype.Service;
import com.worldatlas.bot.repository.CityPhotoRepository;
import com.worldatlas.bot.entity.CityPhoto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.client.RestTemplate;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class LandmarkService {
    
    @Autowired
    private CityPhotoRepository cityPhotoRepository;
    private final RestTemplate restTemplate = new RestTemplate();
    private final Map<String, String> cache = new ConcurrentHashMap<>();

    public String getCityImageUrl(String cityName) {
        return getCityImageUrl(cityName, null);
    }

    @SuppressWarnings("unchecked")
    public String getCityImageUrl(String cityName, String lang) {
        if (cityName == null || cityName.trim().isEmpty()) return null;
        
        // Check DB cache first
        try {
            CityPhoto cached = cityPhotoRepository.findById(cityName.trim()).orElse(null);
            if (cached != null && cached.getPhotoUrl() != null && !cached.getPhotoUrl().isEmpty()) {
                System.out.println("📸 Photo cache HIT for: " + cityName);
                return cached.getPhotoUrl();
            }
        } catch (Exception e) {
            System.out.println("⚠️ Photo cache read error: " + e.getMessage());
        }
        
        // Fetch from Wikipedia/Wikimedia
        String url = fetchFromWikipedia(cityName, lang);
        
        // Save to DB cache if found
        if (url != null && !url.isEmpty()) {
            try {
                CityPhoto photo = new CityPhoto(cityName.trim(), url);
                cityPhotoRepository.save(photo);
                System.out.println("📸 Photo cached for: " + cityName);
            } catch (Exception e) {
                System.out.println("⚠️ Photo cache write error: " + e.getMessage());
            }
        }
        
        return url;
    }
    
    private String fetchFromWikipedia(String cityName, String lang) {
        if (cityName == null || cityName.trim().isEmpty()) return null;
        String ck = cityName + "|" + (lang == null ? "any" : lang);
        if (cache.containsKey(ck)) return cache.get(ck);

        String title = cityName.trim().replace(' ', '_');
        String enc = URLEncoder.encode(title, StandardCharsets.UTF_8).replace("+", "%20");
        boolean cyrillic = title.chars().anyMatch(c -> c >= 0x400 && c <= 0x4FF);
        String[] hosts = cyrillic
            ? new String[]{"ru.wikipedia.org", "en.wikipedia.org"}
            : new String[]{"en.wikipedia.org", "ru.wikipedia.org"};

        for (String host : hosts) {
            String u = thumbByTitle(host, enc);
            if (u != null) { cache.put(ck, u); return u; }
        }
        for (String host : hosts) {
            String u = thumbBySearch(host, enc);
            if (u != null) { cache.put(ck, u); return u; }
        }
        String seed = cityName.trim().replaceAll("[^A-Za-zА-Яа-я0-9]", "_");
        String fallback = "https://picsum.photos/seed/" + java.net.URLEncoder.encode(seed, java.nio.charset.StandardCharsets.UTF_8) + "/800/450";
        cache.put(ck, fallback);
        return fallback;
    }


    @SuppressWarnings("unchecked")
    private String thumbByTitle(String host, String encTitle) {
        try {
            String url = "https://" + host + "/w/api.php?action=query&titles=" + encTitle
                + "&prop=pageimages&format=json&pithumbsize=800&redirects=1";
            Map<String, Object> resp = restTemplate.getForObject(url, Map.class);
            return extract(resp);
        } catch (Exception e) { return null; }
    }

    @SuppressWarnings("unchecked")
    private String thumbBySearch(String host, String encTitle) {
        try {
            String url = "https://" + host + "/w/api.php?action=query&generator=search&gsrsearch="
                + encTitle + "&gsrlimit=1&prop=pageimages&format=json&pithumbsize=800";
            Map<String, Object> resp = restTemplate.getForObject(url, Map.class);
            return extract(resp);
        } catch (Exception e) { return null; }
    }

    @SuppressWarnings("unchecked")
    private String extract(Map<String, Object> resp) {
        if (resp == null) return null;
        Object q = resp.get("query");
        if (!(q instanceof Map)) return null;
        Object p = ((Map<String, Object>) q).get("pages");
        if (!(p instanceof Map)) return null;
        for (Object v : ((Map<String, Object>) p).values()) {
            if (!(v instanceof Map)) continue;
            Object t = ((Map<String, Object>) v).get("thumbnail");
            if (t instanceof Map) {
                Object src = ((Map<String, Object>) t).get("source");
                if (src instanceof String) return (String) src;
            }
        }
        return null;
    }
}
