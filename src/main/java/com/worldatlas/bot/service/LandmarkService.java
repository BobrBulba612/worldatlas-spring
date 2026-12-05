package com.worldatlas.bot.service;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import java.util.Map;

@Service
public class LandmarkService {
    private final RestTemplate restTemplate = new RestTemplate();

    @SuppressWarnings("unchecked")
    public String getCityImageUrl(String cityName) {
        try {
            String url = "https://en.wikipedia.org/w/api.php?action=query&titles=" +
                cityName.replace(" ", "_") + "&prop=pageimages&format=json&pithumbsize=800";
            Map<String, Object> resp = restTemplate.getForObject(url, Map.class);
            if (resp != null && resp.containsKey("query")) {
                Map<String, Object> query = (Map<String, Object>) resp.get("query");
                Map<String, Object> pages = (Map<String, Object>) query.get("pages");
                if (pages != null && !pages.isEmpty()) {
                    Map<String, Object> page = (Map<String, Object>) pages.values().iterator().next();
                    if (page.containsKey("thumbnail")) {
                        Map<String, Object> thumb = (Map<String, Object>) page.get("thumbnail");
                        return (String) thumb.get("source");
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("Landmark error: " + e.getMessage());
        }
        return null;
    }
}
