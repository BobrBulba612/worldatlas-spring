package com.worldatlas.bot.controller;

import com.worldatlas.bot.entity.City;
import com.worldatlas.bot.entity.CustomCity;
import com.worldatlas.bot.entity.Reminder;
import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.service.*;
import com.worldatlas.bot.entity.SupportMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = {"https://web.telegram.org", "https://*.telegram.org"}, allowCredentials = "true")
public class WebAppController {

    private final UserService userService;
    private final CityService cityService;
    private final CustomCityService customCityService;
    private final ReminderService reminderService;
    private final SupportService supportService;
    private final LandmarkService landmarkService;
    private final VisitService visitService;

    @org.springframework.beans.factory.annotation.Autowired
    private com.worldatlas.bot.service.TelegramAuth telegramAuth;

    public WebAppController(UserService userService, CityService cityService,
                            CustomCityService customCityService, ReminderService reminderService,
                            SupportService supportService, LandmarkService landmarkService, VisitService visitService) {
        this.userService = userService;
        this.cityService = cityService;
        this.customCityService = customCityService;
        this.reminderService = reminderService;
        this.supportService = supportService;
        this.landmarkService = landmarkService;
        this.visitService = visitService;
    }

    // ========== ПРОВЕРКА ПОДПИСИ TELEGRAM ==========
    private Long resolveChatId(String initData, String devChatId) {
        // devChatId больше не принимается: только подписанный Telegram initData
        return telegramAuth.verify(initData);
    }

    private Long chatIdFromBody(Map<String, Object> body) {
        return resolveChatId((String) body.get("initData"), (String) body.get("devChatId"));
    }


    private java.time.ZoneId zoneOf(String tz) {
        java.time.ZoneId zone = com.worldatlas.bot.service.TimeZones.parse(tz);
        return zone != null ? zone : java.time.ZoneId.of("UTC");
    }

    private String langOf(Long chatId) {
        User u = userService.getUser(chatId);
        return u != null ? u.getLanguage() : "ru";
    }

    @org.springframework.beans.factory.annotation.Autowired
    private WeatherService weatherService;

    @org.springframework.beans.factory.annotation.Autowired
    private com.worldatlas.bot.service.DigestService digestService;

    /** Домашний город: сначала свой город пользователя, потом общий список. */
    private Map<String, Object> homeInfo(Long chatId, User user, String lang) {
        String home = user == null ? null : user.getHomeCity();
        if (home == null || home.isBlank()) return null;
        if (user.getHomeTimezone() != null) {
            return Map.of("key", home, "name", home.substring(0, 1).toUpperCase() + home.substring(1),
                "timezone", user.getHomeTimezone());
        }
        for (CustomCity cc : customCityService.getUserCustomCities(chatId)) {
            if (cc.getName().equalsIgnoreCase(home)) {
                return Map.of("key", cc.getName(), "name", cc.getName(), "timezone", cc.getTimezone());
            }
        }
        try {
            return cityJson(cityService.findCity(home), lang);
        } catch (Exception e) {
            return null;
        }
    }

    /** Свой город человека в том же виде, что и города из общего списка; null, если такого нет. */
    private City customAsCity(Long chatId, String name) {
        for (CustomCity cc : customCityService.getUserCustomCities(chatId)) {
            java.time.ZoneId zone = com.worldatlas.bot.service.TimeZones.parse(cc.getTimezone());
            if (zone != null && cc.getName().equalsIgnoreCase(name)) {
                return new City(cc.getName(), zone.getId(), "", "");
            }
        }
        return null;
    }

    private Map<String, Object> cityJson(City c, String lang) {
        if (c == null) return null;
        Map<String, Object> m = new HashMap<>();
        m.put("key", c.getName());
        m.put("name", cityService.getCityNameLocalized(c, lang));
        m.put("timezone", c.getTimezone());
        m.put("country", cityService.getCountryLocalized(c, lang));
        // оба языка сразу: приложение переключает язык без ожидания сервера
        m.put("nameRu", cityService.getCityNameLocalized(c, "ru"));
        m.put("nameEn", cityService.getCityNameLocalized(c, "en"));
        m.put("countryRu", cityService.getCountryLocalized(c, "ru"));
        m.put("countryEn", cityService.getCountryLocalized(c, "en"));
        return m;
    }

    private Map<String, Object> reminderJson(Reminder r, String lang) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", r.getId());
        City c = cityService.findCity(r.getCityName());
        m.put("city", c != null ? cityService.getCityNameLocalized(c, lang) : r.getCityName());
        m.put("time", r.getTime());
        m.put("text", r.getText());
        m.put("days", r.getDays());
        m.put("daysRu", ReminderScheduler.daysText(r.getDays(), false));
        m.put("daysEn", ReminderScheduler.daysText(r.getDays(), true));
        return m;
    }

    private List<Map<String, Object>> reminderList(Long chatId, String lang) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Reminder r : reminderService.list(chatId)) list.add(reminderJson(r, lang));
        return list;
    }

    // ========== СОГЛАШЕНИЕ ==========
    @GetMapping("/terms")
    public Map<String, Object> terms(@RequestParam(required = false) String lang) {
        boolean en = "en".equals(lang);
        return Map.of("title", Terms.title(en), "sections", Terms.sections(en).stream()
            .map(s -> Map.of("heading", s.heading(), "body", s.body())).toList());
    }

    @PostMapping("/terms/accept")
    public Map<String, Object> acceptTerms(@RequestBody Map<String, Object> body) {
        Long chatId = chatIdFromBody(body);
        User user = chatId == null ? null : userService.getUser(chatId);
        if (user == null) return Map.of("ok", false);
        user.setTermsVersion(Terms.VERSION);
        userService.saveUser(user);
        return Map.of("ok", true);
    }

    // ========== СОСТОЯНИЕ ПОЛЬЗОВАТЕЛЯ ==========
    @GetMapping("/state")
    public Map<String, Object> state(@RequestParam(required = false) String initData,
                                     @RequestParam(required = false) String devChatId) {
        Map<String, Object> out = new HashMap<>();
        TelegramAuth.Profile profile = telegramAuth.profile(initData);
        if (profile == null) { out.put("error", "unauthorized"); return out; }
        Long chatId = profile.id();
        try { visitService.hit(chatId); } catch (Exception ignored) {}
        User user = userService.findOrCreate(chatId, profile.username(), profile.firstName(), profile.lastName());
        String lang = user.getLanguage();
        out.put("lang", lang);
        out.put("timeFormat", user.getTimeFormat());
        out.put("homeCity", homeInfo(chatId, user, lang));
        out.put("showHomeComparison", user.isShowHomeComparison());
        out.put("showLandmark", user.getShowLandmark());
        out.put("role", user.getRole().name());
        out.put("showWeather", user.getShowWeather());
        out.put("showSunriseSunset", user.getShowSunriseSunset());
        out.put("simpleMode", Boolean.TRUE.equals(user.getSimpleMode()));
        out.put("termsAccepted", Terms.accepted(user));
        List<Map<String, Object>> favs = new ArrayList<>();
        for (String f : user.getFavorites()) {
            City own = customAsCity(chatId, f);
            Map<String, Object> c = cityJson(own != null ? own : cityService.findCity(f), lang);
            if (c != null) favs.add(c);
        }
        out.put("favorites", favs);
        List<Map<String, Object>> customs = new ArrayList<>();
        for (CustomCity cc : customCityService.getUserCustomCities(chatId)) {
            Map<String, Object> m = new HashMap<>();
            m.put("id", cc.getId());
            m.put("name", cc.getName());
            m.put("timezone", cc.getTimezone());
            customs.add(m);
        }
        out.put("customCities", customs);
        out.put("reminders", reminderList(chatId, lang));
        return out;
    }

    // ========== ПОИСК ГОРОДОВ ==========
    @GetMapping("/cities/search")
    public List<Map<String, Object>> search(@RequestParam String q,
                                            @RequestParam(required = false) String initData,
                                            @RequestParam(required = false) String devChatId) {
        Long chatId = resolveChatId(initData, devChatId);
        String lang = chatId != null ? langOf(chatId) : "ru";
        List<Map<String, Object>> out = new ArrayList<>();
        List<City> found = cityService.searchBilingual(q);
        for (int i = 0; i < found.size() && i < 20; i++) out.add(cityJson(found.get(i), lang));
        return out;
    }

    // ========== ИЗБРАННОЕ ==========
    @PostMapping("/favorites/toggle")
    public Map<String, Object> toggleFav(@RequestBody Map<String, Object> body) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = chatIdFromBody(body);
        if (chatId == null) { out.put("ok", false); return out; }
        String key = (String) body.get("key");
        Boolean add = (Boolean) body.get("add");
        if (add != null && add) userService.addFavorite(chatId, key);
        else userService.removeFavorite(chatId, key);
        out.put("ok", true);
        return out;
    }

    // ========== ДОМАШНИЙ ГОРОД ==========
    @PostMapping("/home")
    public Map<String, Object> home(@RequestBody Map<String, Object> body) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = chatIdFromBody(body);
        if (chatId == null) { out.put("ok", false); return out; }
        String key = (String) body.get("key");
        if (key == null || key.isBlank()) {
            userService.removeHomeCity(chatId);
            out.put("ok", true);
            return out;
        }
        // часовой пояс пользователь вводит вручную
        String timezone = body.get("timezone") instanceof String z ? z.trim() : "";
        if (com.worldatlas.bot.service.TimeZones.parse(timezone) == null) {
            out.put("ok", false);
            out.put("error", "bad_timezone");
            return out;
        }
        String home = key.trim().toLowerCase();
        if (home.length() > 100) { out.put("ok", false); return out; }
        userService.setHomeCity(chatId, home, timezone);
        digestService.changeZone(chatId, com.worldatlas.bot.service.TimeZones.parse(timezone));
        out.put("ok", true);
        return out;
    }

    // ========== НАПОМИНАЛКИ ==========
    @PostMapping("/reminders")
    public Map<String, Object> createReminder(@RequestBody Map<String, Object> body) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = chatIdFromBody(body);
        if (chatId == null) { out.put("ok", false); return out; }
        String key = (String) body.get("key");
        String time = (String) body.get("time");
        String text = (String) body.get("text");
        String days = (String) body.get("days");
        if (time == null || !time.matches("([01]?\\d|2[0-3]):[0-5]\\d")) { out.put("ok", false); out.put("error", "bad_time"); return out; }
        if (time.length() == 4) time = "0" + time;
        if (cityService.findCity(key) == null) { out.put("ok", false); out.put("error", "city_not_found"); return out; }
        if ("all".equals(days)) days = "mon,tue,wed,thu,fri,sat,sun";
        if (!ReminderScheduler.validateDays(days)) { out.put("ok", false); out.put("error", "bad_days"); return out; }
        if (text != null && text.length() > 500) text = text.substring(0, 500);
        if (!reminderService.createReminder(chatId, key, time, text == null ? "" : text, days)) {
            out.put("ok", false);
            out.put("error", "limit");
            return out;
        }
        out.put("ok", true);
        out.put("reminders", reminderList(chatId, langOf(chatId)));
        return out;
    }

    @PostMapping("/reminders/delete")
    public Map<String, Object> deleteReminder(@RequestBody Map<String, Object> body) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = chatIdFromBody(body);
        if (chatId == null) { out.put("ok", false); return out; }
        out.put("ok", body.get("id") instanceof Number id && reminderService.delete(chatId, id.longValue()));
        return out;
    }

    // ========== ПОЛЬЗОВАТЕЛЬСКИЕ ГОРОДА ==========
    @PostMapping("/custom")
    public Map<String, Object> createCustom(@RequestBody Map<String, Object> body) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = chatIdFromBody(body);
        if (chatId == null) { out.put("ok", false); return out; }
        String name = (String) body.get("name");
        String timezone = (String) body.get("timezone");
        name = com.worldatlas.bot.service.CustomCityService.cleanName(name);
        if (name.isEmpty() || timezone == null || !timezone.matches("[+-](0?\\d|1[0-2])")
                || !customCityService.canCreateMoreCities(chatId) || customCityService.isNameTakenByUser(chatId, name)) {
            out.put("ok", false); return out;
        }
        CustomCity cc = customCityService.createCustomCity(chatId, name, timezone);
        Map<String, Object> m = new HashMap<>();
        m.put("id", cc.getId());
        m.put("name", cc.getName());
        m.put("timezone", cc.getTimezone());
        out.put("ok", true);
        out.put("city", m);
        return out;
    }

    @PostMapping("/custom/delete")
    public Map<String, Object> deleteCustom(@RequestBody Map<String, Object> body) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = chatIdFromBody(body);
        if (chatId == null) { out.put("ok", false); return out; }
        Object idObj = body.get("id");
        Long id = idObj instanceof Number ? ((Number) idObj).longValue() : null;
        if (id == null) { out.put("ok", false); return out; }
        for (CustomCity cc : customCityService.getUserCustomCities(chatId)) {
            if (cc.getId().equals(id)) {
                customCityService.deleteCustomCity(cc);
                out.put("ok", true);
                return out;
            }
        }
        out.put("ok", false);
        return out;
    }

    // ========== НАСТРОЙКИ ==========
    @PostMapping("/settings")
    public Map<String, Object> settings(@RequestBody Map<String, Object> body) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = chatIdFromBody(body);
        if (chatId == null) { out.put("ok", false); return out; }
        String lang = (String) body.get("lang");
        String format = (String) body.get("format");
        if ("ru".equals(lang) || "en".equals(lang)) userService.setLanguage(chatId, lang);
        if ("12".equals(format) || "24".equals(format)) userService.setTimeFormat(chatId, format);
        out.put("ok", true);
        return out;
    }


    // ========== ПЕРЕКЛЮЧЕНИЕ НАСТРОЕК (для Mini App) ==========
    @PostMapping("/settings/{key}")
    public Map<String, Object> toggleSetting(@PathVariable String key,
                                             @RequestParam Boolean value,
                                             @RequestBody Map<String, Object> body) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = chatIdFromBody(body);
        if (chatId == null) {
            // Пробуем получить из параметров запроса
            String initData = (String) body.get("initData");
            String devChatId = (String) body.get("devChatId");
            chatId = resolveChatId(initData, devChatId);
        }
        if (chatId == null) { out.put("ok", false); return out; }
        
        User user = userService.getUser(chatId);
        if (user == null) { out.put("ok", false); return out; }
        
        switch (key) {
            case "showHomeComparison":
                userService.setShowHomeComparison(chatId, value);
                break;
            case "showWeather":
                user.setShowWeather(value);
                userService.saveUser(user);
                break;
            case "showSunriseSunset":
                user.setShowSunriseSunset(value);
                userService.saveUser(user);
                break;
            case "simpleMode":
                user.setSimpleMode(value);
                userService.saveUser(user);
                break;
            case "showLandmark":
                user.setShowLandmark(value);
                userService.saveUser(user);
                break;
            default:
                out.put("ok", false);
                return out;
        }
        
        out.put("ok", true);
        out.put("value", value);
        return out;
    }

    // ========== РАЗНИЦА ВО ВРЕМЕНИ ==========
    @GetMapping("/diff")
    public Map<String, Object> timeDiff(@RequestParam String city1,
                                        @RequestParam String city2,
                                        @RequestParam(required = false) String initData,
                                        @RequestParam(required = false) String devChatId) {
        Map<String, Object> out = new HashMap<>();
        City c1 = cityService.findCity(city1);
        if (c1 == null) { for (City x : cityService.searchBilingual(city1)) { c1 = x; break; } }
        City c2 = cityService.findCity(city2);
        if (c2 == null) { for (City x : cityService.searchBilingual(city2)) { c2 = x; break; } }
        
        if (c1 == null || c2 == null) {
            out.put("ok", false);
            out.put("error", "city_not_found");
            return out;
        }
        
        try {
            java.time.ZoneId z1 = zoneOf(c1.getTimezone());
            java.time.ZoneId z2 = zoneOf(c2.getTimezone());
            java.time.ZonedDateTime now1 = java.time.ZonedDateTime.now(z1);
            java.time.ZonedDateTime now2 = now1.withZoneSameInstant(z2);
            
            long diffMinutes = (now2.getOffset().getTotalSeconds() - now1.getOffset().getTotalSeconds()) / 60L;
            long hours = Math.abs(diffMinutes) / 60;
            long minutes = Math.abs(diffMinutes) % 60;
            String sign = diffMinutes >= 0 ? "+" : "-";
            
            out.put("ok", true);
            out.put("city1", cityJson(c1, "en"));
            out.put("city2", cityJson(c2, "en"));
            out.put("diff", String.format("%s%dh %dm", sign, hours, minutes));
            out.put("time1", now1.toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
            out.put("time2", now2.toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
            out.put("date1", now1.toLocalDate().toString());
            out.put("date2", now2.toLocalDate().toString());
        } catch (Exception e) {
            out.put("ok", false);
            out.put("error", e.getMessage());
        }
        return out;
    }

    // ========== СПРАВКА ==========
    @GetMapping("/help")
    public Map<String, Object> help(@RequestParam(required = false) String lang) {
        Map<String, Object> out = new HashMap<>();
        String l = "en".equals(lang) ? "en" : "ru";
        
        if ("en".equals(l)) {
            out.put("title", "🌍 World Time Map Bot");
            out.put("features", java.util.Arrays.asList(
                "🕐 **World Clock** - Track time in multiple cities worldwide",
                "🔁 **Time Converter** - Convert time between any two cities",
                "🔢 **Time Difference** - See hours difference between cities",
                "⏰ **Reminders** - Set reminders for specific times in any city",
                "⭐ **Favorites** - Save cities for quick access",
                "🏙️ **Custom Cities** - Create your own cities with any timezone",
                "🌐 **Multi-language** - Switch between Russian and English",
                "💬 **Support** - Contact developer directly"
            ));
            out.put("commands", java.util.Arrays.asList(
                "/start - Start the bot",
                "/worldclock - Show world clock",
                "/convert - Convert time from home city",
                "/diff - Time difference between cities",
                "/remind - Create a reminder",
                "/remind_list - View your reminder",
                "/delete_remind - Delete reminder",
                "/home - Set home city",
                "/search_city - Search for a city",
                "/view_favorites - Your favorite cities",
                "/create_custom - Create custom city",
                "/list_custom - List custom cities",
                "/delete_custom - Delete custom city",
                "/lang - Change language",
                "/help - Bot help"
            ));
        } else {
            out.put("title", "🌍 World Time Map Бот");
            out.put("features", java.util.Arrays.asList(
                "🕐 **Мировые часы** - Отслеживайте время в городах по всему миру",
                "🔁 **Конвертер времени** - Переводите время между любыми городами",
                "🔢 **Разница во времени** - Разница в часах между городами",
                "⏰ **Напоминалки** - Установите напоминания на определённое время",
                "⭐ **Избранное** - Сохраняйте города для быстрого доступа",
                "🏙️ **Свои города** - Создавайте города с любым часовым поясом",
                "🌐 **Мультиязычность** - Переключение между русским и английским",
                "💬 **Поддержка** - Связь с разработчиком"
            ));
            out.put("commands", java.util.Arrays.asList(
                "/start - Запустить бота",
                "/worldclock - Показать мировые часы",
                "/convert - Конвертировать время из домашнего города",
                "/diff - Разница во времени между городами",
                "/remind - Создать напоминалку",
                "/remind_list - Посмотреть напоминалку",
                "/delete_remind - Удалить напоминалку",
                "/home - Установить домашний город",
                "/search_city - Поиск города",
                "/view_favorites - Ваши избранные города",
                "/create_custom - Создать свой город",
                "/list_custom - Список своих городов",
                "/delete_custom - Удалить свой город",
                "/lang - Сменить язык",
                "/help - Помощь"
            ));
        }
        return out;
    }

    // ========== ИНФОРМАЦИЯ О ГОРОДЕ ==========
    @GetMapping("/city/info")
    public Map<String, Object> cityInfo(@RequestParam String key,
                                       @RequestParam(defaultValue = "false") boolean details,
                                       @RequestParam(required = false) String initData,
                                       @RequestParam(required = false) String devChatId) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = resolveChatId(initData, devChatId);
        String lang = chatId != null ? langOf(chatId) : "ru";
        
        City own = chatId == null ? null : customAsCity(chatId, key);
        City c = own != null ? own : cityService.findCity(key);
        if (c == null) {
            out.put("ok", false);
            return out;
        }
        
        out.put("ok", true);
        out.put("city", cityJson(c, lang));
        out.put("info", cityService.getCityInfo(c, lang));
        out.put("country", cityService.getCountryLocalized(c, lang));
        out.put("continent", cityService.getContinentLocalized(c, lang));
        
        java.time.ZonedDateTime now = java.time.ZonedDateTime.now(java.time.ZoneId.of(c.getTimezone()));
        out.put("currentTime", now.toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")));
        out.put("currentDate", now.toLocalDate().toString());
        out.put("dayOfWeek", now.getDayOfWeek().toString());

        User user = chatId != null ? userService.getUser(chatId) : null;
        if (user == null) return out;

        // разница: этот город относительно домашнего
        Map<String, Object> home = user.isShowHomeComparison() ? homeInfo(chatId, user, lang) : null;
        if (home != null) {
            java.time.Instant instant = now.toInstant();
            int city = now.getOffset().getTotalSeconds();
            int base = zoneOf((String) home.get("timezone")).getRules().getOffset(instant).getTotalSeconds();
            out.put("diffMinutes", (city - base) / 60);
            out.put("homeName", home.get("name"));
        }

        if (details) {
            boolean showWeather = Boolean.TRUE.equals(user.getShowWeather());
            boolean showSun = Boolean.TRUE.equals(user.getShowSunriseSunset());
            if (showWeather || showSun) {
                Map<String, Object> w = weatherService.getWeather(c.getName(), lang);
                if (w == null) {
                    out.put("weatherError", true);
                } else {
                    if (showWeather) out.put("weather", w);
                    if (showSun && w.get("sunrise") instanceof Number rise && w.get("sunset") instanceof Number set) {
                        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(now.getZone());
                        out.put("sunrise", f.format(java.time.Instant.ofEpochSecond(rise.longValue())));
                        out.put("sunset", f.format(java.time.Instant.ofEpochSecond(set.longValue())));
                    }
                }
            }
        }
        return out;
    }

    @GetMapping("/city/landmarks")
    public Map<String, Object> getLandmarks(@RequestParam String city, @RequestParam(required = false) String initData) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = resolveChatId(initData, null);
        City c = chatId != null ? cityService.findCity(city) : null;
        if (c == null) { out.put("ok", false); return out; }
        out.put("ok", true);
        out.put("items", landmarkService.getLandmarks(cityService.getCityNameLocalized(c, langOf(chatId)), langOf(chatId)));
        return out;
    }

    @GetMapping("/city/photo")
    public Map<String, Object> getCityPhoto(@RequestParam String city, @RequestParam(required = false) String initData) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = resolveChatId(initData, null);
        if (chatId == null) { out.put("ok", false); return out; }
        City c = cityService.findCity(city);
        String url = landmarkService.getCityImageUrl(c != null ? c.getName() : city, langOf(chatId));
        out.put("ok", true);
        out.put("url", url != null ? url : "");
        return out;
    }

    // ========== ДВА ФОТО ДЛЯ КАРТОЧКИ ГОРОДА ==========
    @GetMapping("/city/pictures")
    public Map<String, Object> getCityPictures(@RequestParam String city, @RequestParam(required = false) String initData) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = resolveChatId(initData, null);
        if (chatId == null) { out.put("ok", false); return out; }
        String lang = langOf(chatId);
        City c = cityService.findCity(city);
        String name = c != null ? cityService.getCityNameLocalized(c, lang) : city;

        Map<String, String> found = new LinkedHashMap<>();   // адрес -> подпись
        String main = landmarkService.getCityImageUrl(c != null ? c.getName() : city, lang);
        if (main != null && !main.isEmpty()) found.put(main, name);
        if (c != null) {
            for (Map<String, String> place : landmarkService.getLandmarks(name, lang)) {
                if (found.size() >= 2) break;
                found.putIfAbsent(place.get("image"), place.get("title"));
            }
        }
        List<Map<String, String>> items = new ArrayList<>();
        found.forEach((url, title) -> items.add(Map.of("title", title, "image", url,
            "proxy", "/api/img?u=" + java.net.URLEncoder.encode(url, StandardCharsets.UTF_8))));
        out.put("ok", true);
        out.put("items", items);
        return out;
    }

}
