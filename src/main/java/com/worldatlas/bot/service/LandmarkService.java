package com.worldatlas.bot.service;

import com.worldatlas.bot.entity.CityPhoto;
import com.worldatlas.bot.repository.CityPhotoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Фото города и его красивых мест из Wikipedia. */
@Service
public class LandmarkService {
    private static final int MAX_PLACES = 6;
    // Wikimedia требует осмысленный User-Agent, иначе может отвечать 403
    private static final String USER_AGENT = "WorldAtlasBot/1.0 (https://t.me/WorldTimeMap)";

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final Pattern BEAUTIFUL = Pattern.compile(
        "\\b(музе[йя]|собор|храм|церковь|мечеть|синагог|пагод|кремль|крепост|замок|дворец|театр|памятник|монумент|мемориал"
        + "|мост\\b|башня|площадь|парк\\b|сад\\b|набережная|усадьб|часовн|фонтан|галерея|зоопарк|маяк|водопад"
        + "|museum|cathedral|church|mosque|temple|shrine|synagogue|castle|fortress|palace|theat(re|er)|monument|memorial"
        + "|bridge\\b|tower\\b|square\\b|park\\b|garden|embankment|gallery|opera|basilica|zoo\\b|lighthouse|waterfall)", FLAGS);
    private static final Pattern BORING = Pattern.compile(
        "\\b(метро|станци|школ|университет|институт|компани|клуб|metro|station|school|university|institute|company|club)", FLAGS);

    @Autowired
    private CityPhotoRepository cityPhotoRepository;

    private final RestTemplate restTemplate;
    private final Map<String, List<Map<String, String>>> placesCache = new ConcurrentHashMap<>();

    public LandmarkService() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(4000);
        factory.setReadTimeout(6000);
        restTemplate = new RestTemplate(factory);
        restTemplate.getInterceptors().add((request, body, execution) -> {
            request.getHeaders().set("User-Agent", USER_AGENT);
            return execution.execute(request, body);
        });
    }

    /** file_id готовой картинки города в Telegram или null. */
    public String getCardFileId(String key) {
        try {
            return cityPhotoRepository.findById("card:" + key).map(CityPhoto::getPhotoUrl).orElse(null);
        } catch (Exception e) {
            return null;
        }
    }

    public void saveCardFileId(String key, String fileId) {
        try {
            cityPhotoRepository.save(new CityPhoto("card:" + key, fileId));
        } catch (Exception e) {
            System.out.println("⚠️ Card photo not saved: " + e.getMessage());
        }
    }

    public String getCityImageUrl(String cityName) {
        return getCityImageUrl(cityName, null);
    }

    public String getCityImageUrl(String cityName, String lang) {
        if (cityName == null || cityName.isBlank()) return null;
        String key = cityName.trim();
        try {
            CityPhoto cached = cityPhotoRepository.findById(key).orElse(null);
            if (cached != null && cached.getPhotoUrl() != null && !cached.getPhotoUrl().isEmpty()
                    && !cached.getPhotoUrl().contains("/800px-")) {
                return cached.getPhotoUrl();
            }
            Map<String, Object> page = findCityPage(key, wikiLang(key, lang));
            String url = page == null ? null : thumbnail(page);
            if (url != null) cityPhotoRepository.save(new CityPhoto(key, url));
            return url;
        } catch (Exception e) {
            System.out.println("⚠️ Photo error for " + key + ": " + e.getMessage());
            return null;
        }
    }

    /** До 6 достопримечательностей в радиусе 10 км: [{title, image, url}] */
    public List<Map<String, String>> getLandmarks(String cityName, String lang) {
        if (cityName == null || cityName.isBlank()) return List.of();
        String name = cityName.trim();
        String wiki = wikiLang(name, lang);
        String key = wiki + "|" + name.toLowerCase();
        List<Map<String, String>> cached = placesCache.get(key);
        if (cached != null) return cached;
        try {
            Map<String, Object> city = findCityPage(name, wiki);
            if (city == null) return List.of();
            Map<?, ?> point = (Map<?, ?>) ((List<?>) city.get("coordinates")).get(0);
            String search = "nearcoord:10km," + point.get("lat") + "," + point.get("lon");

            List<Map<String, String>> result = new ArrayList<>();
            // сортировка по числу ссылок = самые известные места первыми
            for (Map<String, Object> page : query(wiki, "generator=search&gsrsearch=" + encode(search)
                    + "&gsrsort=incoming_links_desc&gsrlimit=50"
                    + "&prop=pageimages%7Cdescription&piprop=thumbnail&pithumbsize=960&pilimit=50")) {
                String title = String.valueOf(page.get("title"));
                String about = title + " " + page.getOrDefault("description", "");
                String image = thumbnail(page);
                if (image == null || !BEAUTIFUL.matcher(about).find() || BORING.matcher(about).find()) continue;
                result.add(Map.of("title", title, "image", image,
                    "url", "https://" + wiki + ".wikipedia.org/wiki/" + encode(title.replace(' ', '_'))));
                if (result.size() == MAX_PLACES) break;
            }
            if (!result.isEmpty()) placesCache.put(key, result);
            return result;
        } catch (Exception e) {
            System.out.println("⚠️ Landmarks error for " + name + ": " + e.getMessage());
            return List.of();
        }
    }

    private static String wikiLang(String name, String lang) {
        boolean cyrillic = name.codePoints()
            .anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.CYRILLIC);
        return cyrillic || !"en".equals(lang) && lang != null ? "ru" : "en";
    }

    /** Статья о городе: берём только страницу, у которой есть координаты. */
    private Map<String, Object> findCityPage(String name, String wiki) {
        String title = Arrays.stream(name.split(" "))
            .filter(w -> !w.isEmpty())
            .map(w -> w.substring(0, 1).toUpperCase() + w.substring(1))
            .reduce((a, b) -> a + " " + b).orElse(name);
        String props = "&prop=coordinates%7Cpageimages&piprop=thumbnail&pithumbsize=960";
        for (Map<String, Object> page : query(wiki, "titles=" + encode(title) + "&redirects=1" + props)) {
            if (page.get("coordinates") != null) return page;
        }
        String suffix = "ru".equals(wiki) ? " город" : " city";
        for (Map<String, Object> page : query(wiki, "generator=search&gsrlimit=5&gsrsearch=" + encode(title + suffix) + props)) {
            if (page.get("coordinates") != null) return page;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> query(String wiki, String params) {
        URI uri = URI.create("https://" + wiki + ".wikipedia.org/w/api.php?action=query&format=json&formatversion=2&" + params);
        Map<String, Object> response = restTemplate.getForObject(uri, Map.class);
        if (response == null || !(response.get("query") instanceof Map<?, ?> q) || !(q.get("pages") instanceof List<?>)) {
            return List.of();
        }
        List<Map<String, Object>> pages = new ArrayList<>((List<Map<String, Object>>) q.get("pages"));
        pages.sort(Comparator.comparingInt(p -> ((Number) p.getOrDefault("index", 0)).intValue()));
        return pages;
    }

    private static String thumbnail(Map<String, Object> page) {
        if (!(page.get("thumbnail") instanceof Map<?, ?> t) || !(t.get("source") instanceof String src)) return null;
        String lower = src.toLowerCase();
        for (String bad : new String[]{"flag", "coat_of_arms", "location_map", "logo", "wordmark", ".svg"}) {
            if (lower.contains(bad)) return null;
        }
        return src;
    }

    private static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
