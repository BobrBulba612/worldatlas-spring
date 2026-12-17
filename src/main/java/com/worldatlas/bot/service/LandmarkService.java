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
        
        String url = null;
        
        // 1. Direct page image from English Wikipedia
        url = thumbByTitle("en.wikipedia.org", enc);
        if (url != null && !isBadImage(url)) { cache.put(ck, url); return url; }
        
        // 2. Russian Wikipedia
        url = thumbByTitle("ru.wikipedia.org", enc);
        if (url != null && !isBadImage(url)) { cache.put(ck, url); return url; }
        
        // 3. Search on English Wikipedia
        url = thumbBySearch("en.wikipedia.org", enc);
        if (url != null && !isBadImage(url)) { cache.put(ck, url); return url; }
        
        // 4. Search on Russian Wikipedia  
        url = thumbBySearch("ru.wikipedia.org", enc);
        if (url != null && !isBadImage(url)) { cache.put(ck, url); return url; }
        
        // 5. Try with "city" suffix for disambiguation
        String encCity = URLEncoder.encode(title + "_city", StandardCharsets.UTF_8).replace("+", "%20");
        url = thumbBySearch("en.wikipedia.org", encCity);
        if (url != null && !isBadImage(url)) { cache.put(ck, url); return url; }
        
        // NO Picsum fallback — return null so UI hides photo gracefully
        cache.put(ck, null);
        return null;
    }
    
    /** Check if image URL is likely bad (placeholder, icon, etc.) */
    private boolean isBadImage(String url) {
        if (url == null) return true;
        String lower = url.toLowerCase();
        // Reject tiny thumbnails, icons, flags, maps
        if (lower.contains("flag") || lower.contains("coat_of_arms") 
            || lower.contains("location_map") || lower.contains("icon")
            || lower.contains("logo") || lower.contains("wordmark")) return true;
        // Reject very small images (< 200px width in URL pattern like /200px-)
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("/(\\d+)px-").matcher(lower);
        if (m.find()) {
            int px = Integer.parseInt(m.group(1));
            if (px < 200) return true;
        }
        return false;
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
