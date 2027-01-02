package com.worldatlas.bot.controller;

import com.worldatlas.bot.entity.City;
import com.worldatlas.bot.entity.CustomCity;
import com.worldatlas.bot.entity.Reminder;
import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.service.*;
import com.worldatlas.bot.entity.SupportMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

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
    /** ID из подписанного Telegram initData; null — подписи нет или человек заблокирован. */
    @org.springframework.beans.factory.annotation.Autowired
    private com.worldatlas.bot.service.DesktopAuth desktopAuth;

    /** Попытки ввести код: не больше 30 в минуту на всех. */
    private final com.github.benmanes.caffeine.cache.Cache<String, java.util.concurrent.atomic.AtomicInteger> logins =
        com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
            .expireAfterWrite(java.time.Duration.ofMinutes(1)).build();

    @PostMapping("/desktop/login")
    public Map<String, Object> desktopLogin(@RequestBody Map<String, Object> body) {
        if (logins.get("all", k -> new java.util.concurrent.atomic.AtomicInteger()).incrementAndGet() > 30) {
            return Map.of("ok", false, "error", "too_fast");
        }
        String token = desktopAuth.login((String) body.get("code"));
        return token == null ? Map.of("ok", false, "error", "code") : Map.of("ok", true, "token", token);
    }

    /** Регистрации без Telegram: не больше 20 в час на всех, чтобы не наплодить аккаунтов скриптом. */
    private final com.github.benmanes.caffeine.cache.Cache<String, java.util.concurrent.atomic.AtomicInteger> signups =
        com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
            .expireAfterWrite(java.time.Duration.ofHours(1)).build();

    @PostMapping("/desktop/register")
    public Map<String, Object> desktopRegister(@RequestBody Map<String, Object> body) {
        java.util.concurrent.atomic.AtomicInteger count = signups.get("all", k -> new java.util.concurrent.atomic.AtomicInteger());
        if (count.get() >= 20) return Map.of("ok", false, "error", "too_fast");
        String password = (String) body.get("password");
        if (!com.worldatlas.bot.service.DesktopAuth.goodPassword(password)) return Map.of("ok", false, "error", "password");
        try {
            User user = userService.createApp((String) body.get("username"), (String) body.get("nick"), (String) body.get("lang"));
            count.incrementAndGet();
            desktopAuth.setPassword(user.getChatId(), password);
            return Map.of("ok", true, "token", desktopAuth.session(user.getChatId()));
        } catch (IllegalArgumentException e) {
            return Map.of("ok", false, "error", e.getMessage());
        }
    }

    /** Неверные пароли: не больше 5 за 10 минут на аккаунт. */
    private final com.github.benmanes.caffeine.cache.Cache<Long, java.util.concurrent.atomic.AtomicInteger> wrong =
        com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
            .expireAfterWrite(java.time.Duration.ofMinutes(10)).maximumSize(10_000).build();

    /** null — пароль верный, иначе код ошибки. */
    private String passwordError(Long chatId, String password) {
        java.util.concurrent.atomic.AtomicInteger tries = wrong.get(chatId, id -> new java.util.concurrent.atomic.AtomicInteger());
        if (tries.incrementAndGet() > 5) return "too_fast";
        if (!desktopAuth.checkPassword(chatId, password)) return "wrong_password";
        wrong.invalidate(chatId);
        return null;
    }

    /** Отдельный счётчик, чтобы перебор паролей не мешал входу по коду из бота. */
    private final com.github.benmanes.caffeine.cache.Cache<String, java.util.concurrent.atomic.AtomicInteger> passwordLogins =
        com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
            .expireAfterWrite(java.time.Duration.ofMinutes(1)).build();

    @PostMapping("/desktop/password")
    public Map<String, Object> passwordLogin(@RequestBody Map<String, Object> body) {
        if (passwordLogins.get("all", k -> new java.util.concurrent.atomic.AtomicInteger()).incrementAndGet() > 30) {
            return Map.of("ok", false, "error", "too_fast");
        }
        User user = userService.findByUsername(((String) body.getOrDefault("username", "")).trim(), true);
        String error = user == null ? "wrong_password" : passwordError(user.getChatId(), (String) body.get("password"));
        return error != null ? Map.of("ok", false, "error", error)
            : Map.of("ok", true, "token", desktopAuth.session(user.getChatId()));
    }

    /** Смена юзернейма, ника и пароля аккаунта приложения; нужен текущий пароль, если он уже задан. */
    @PostMapping("/account")
    public Map<String, Object> account(@RequestBody Map<String, Object> body) {
        Long chatId = chatIdFromBody(body);
        if (chatId == null || !UserService.isApp(chatId)) return Map.of("ok", false);
        boolean had = desktopAuth.hasPassword(chatId);
        if (had) {
            String error = passwordError(chatId, (String) body.get("password"));
            if (error != null) return Map.of("ok", false, "error", error);
        }
        String next = (String) body.getOrDefault("newPassword", "");
        if ((!had || !next.isEmpty()) && !com.worldatlas.bot.service.DesktopAuth.goodPassword(next)) {
            return Map.of("ok", false, "error", "password");
        }
        try {
            userService.renameApp(chatId, (String) body.get("username"), (String) body.get("nick"));
        } catch (IllegalArgumentException e) {
            return Map.of("ok", false, "error", e.getMessage());
        }
        if (!next.isEmpty()) {
            desktopAuth.setPassword(chatId, next);
            desktopAuth.logoutOthers(chatId, (String) body.get("initData"));
        }
        return Map.of("ok", true);
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.worldatlas.bot.service.UserDataService userDataService;

    /** Всё о человеке текстом — то же, что команда /export в боте. */
    @PostMapping("/account/export")
    public Map<String, Object> exportData(@RequestBody Map<String, Object> body) {
        Long chatId = chatIdFromBody(body);
        if (chatId == null || overLimit(chatId)) return Map.of("ok", false);
        User user = userService.getUser(chatId);
        if (user == null) return Map.of("ok", false);
        return Map.of("ok", true, "text", userDataService.export(chatId, "en".equals(user.getLanguage())));
    }

    /** Удаление своих данных; у аккаунта приложения сначала проверяется пароль. */
    @PostMapping("/account/delete")
    public Map<String, Object> deleteData(@RequestBody Map<String, Object> body) {
        Long chatId = chatIdFromBody(body);
        if (chatId == null || !Boolean.TRUE.equals(body.get("confirm"))) return Map.of("ok", false);
        if (UserService.isApp(chatId) && desktopAuth.hasPassword(chatId)) {
            String error = passwordError(chatId, (String) body.get("password"));
            if (error != null) return Map.of("ok", false, "error", error);
        }
        var bot = com.worldatlas.bot.config.BotConfig.getBot();
        if (bot != null) {
            bot.deleteUserData(chatId);
        } else {
            userDataService.delete(chatId);
            userService.forget(chatId);
        }
        return Map.of("ok", true);
    }

    private Long resolveChatId(String initData) {
        TelegramAuth.Profile who = desktopAuth.profile(initData);
        if (who == null) return null;
        Long chatId = who.id();
        User user = userService.getUser(chatId);
        return user != null && user.isBanned() ? null : chatId;
    }

    /** Не больше 30 запросов погоды и фото в минуту с одного человека. */
    private final com.github.benmanes.caffeine.cache.Cache<Long, java.util.concurrent.atomic.AtomicInteger> heavyRequests =
        com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
            .expireAfterWrite(java.time.Duration.ofMinutes(1)).maximumSize(10_000).build();

    private boolean overLimit(Long chatId) {
        return heavyRequests.get(chatId, id -> new java.util.concurrent.atomic.AtomicInteger()).incrementAndGet() > 30;
    }

    private Long chatIdFromBody(Map<String, Object> body) {
        return resolveChatId((String) body.get("initData"));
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

    @org.springframework.beans.factory.annotation.Autowired
    private GeoService geoService;

    @org.springframework.beans.factory.annotation.Autowired
    private RateLimitService rateLimitService;

    /** Домашний город: сначала свой город пользователя, потом общий список. */
    private Map<String, Object> homeInfo(Long chatId, User user, String lang) {
        String home = user == null ? null : user.getHomeCity();
        if (home == null || home.isBlank()) return null;
        if (user.getHomeTimezone() != null) {
            Map<String, Object> m = new HashMap<>();
            m.put("key", home);
            m.put("name", home.substring(0, 1).toUpperCase() + home.substring(1));
            m.put("timezone", user.getHomeTimezone());
            if (user.getHomeLat() != null && user.getHomeLon() != null) {
                m.put("lat", user.getHomeLat());
                m.put("lon", user.getHomeLon());
            }
            return m;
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
        // с запомненным поясом искать в интернете незачем: свои названия там значат другое
        City c = r.getTimeZone() == null ? cityService.findCity(r.getCityName()) : null;
        m.put("city", cityService.getCityNameLocalized(
            c != null ? c : new City(r.getCityName(), "UTC", "", ""), lang));
        m.put("time", r.getTime());
        m.put("text", r.getText());
        m.put("days", r.getDays());
        m.put("daysRu", ReminderScheduler.daysText(r.getDays(), false));
        m.put("daysEn", ReminderScheduler.daysText(r.getDays(), true));
        // приложению пояс нужен, чтобы самому показать уведомление
        City own = r.getTimeZone() == null && c == null ? cityService.findCity(r.getCityName()) : c;
        m.put("zone", r.getTimeZone() != null ? r.getTimeZone() : own == null ? null : own.getTimezone());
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
    public Map<String, Object> state(@RequestParam(required = false) String initData) {
        Map<String, Object> out = new HashMap<>();
        TelegramAuth.Profile profile = desktopAuth.profile(initData);
        if (profile == null) { out.put("error", "unauthorized"); return out; }
        Long chatId = profile.id();
        try { visitService.hit(chatId); } catch (Exception ignored) {}
        User user = userService.findOrCreate(chatId, profile.username(), profile.firstName(), profile.lastName());
        if (user.isBanned()) { out.put("error", "banned"); return out; }
        String lang = user.getLanguage();
        out.put("username", profile.username());
        out.put("app", UserService.isApp(chatId));
        if (UserService.isApp(chatId)) out.put("hasPassword", desktopAuth.hasPassword(chatId));
        out.put("firstName", profile.firstName());
        out.put("lastName", profile.lastName());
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
                                            @RequestParam(required = false) String initData) {
        Long chatId = resolveChatId(initData);
        List<Map<String, Object>> out = new ArrayList<>();
        // без подписи не ищем: каждый новый запрос тратит лимит геокодера
        if (chatId == null) return out;
        String lang = langOf(chatId);
        List<City> found = cityService.searchBilingual(q);
        for (int i = 0; i < found.size() && i < 20; i++) out.add(cityJson(found.get(i), lang));
        return out;
    }

    @GetMapping("/geo/coords")
    public Map<String, Object> coords(@RequestParam String key,
                                      @RequestParam(required = false) String initData) {
        if (resolveChatId(initData) == null) return Map.of();
        City c = cityService.findCity(key);
        return c == null ? Map.of() : geoService.coords(c.getName());
    }

    /** Погода для плиток на главной: не больше 24 городов за раз, ответы кэширует WeatherService. */
    @GetMapping("/weather")
    public Map<String, Object> weatherTiles(@RequestParam("key") List<String> keys,
                                            @RequestParam(required = false) String initData) {
        Long chatId = resolveChatId(initData);
        Map<String, Object> out = new java.util.concurrent.ConcurrentHashMap<>();
        if (chatId == null || overLimit(chatId)) return out;
        String lang = langOf(chatId);
        keys.stream().limit(24).parallel().forEach(key -> {
            City c = cityService.findCity(key);
            if (c == null) return;
            Map<String, Object> w = weatherService.getWeather(c.getName(), lang);
            if (w != null && w.get("temp") instanceof Number temp) {
                out.put(key, Map.of("t", Math.round(temp.doubleValue()), "i", String.valueOf(w.get("icon"))));
            }
        });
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
        if (key == null || key.isBlank()) { out.put("ok", false); return out; }
        if (add != null && add) {
            // в избранное попадают только существующие города, и не бесконечно
            if (userService.getFavorites(chatId).size() >= 50
                    || (customAsCity(chatId, key) == null && cityService.findCity(key) == null)) {
                out.put("ok", false);
                return out;
            }
            userService.addFavorite(chatId, key);
        } else {
            userService.removeFavorite(chatId, key);
        }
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
        // без символов разметки: название потом попадает в сообщения бота
        String home = key.replaceAll("[<>&|\\p{Cntrl}]", " ").trim().toLowerCase();
        if (home.isEmpty()) { out.put("ok", false); return out; }
        if (home.length() > 100) { out.put("ok", false); return out; }
        Double lat = null;
        Double lon = null;
        if (body.get("lat") instanceof Number la && body.get("lon") instanceof Number lo && onEarth(la, lo)) {
            lat = rounded(la);
            lon = rounded(lo);
        }
        userService.setHomeCity(chatId, home, timezone, lat, lon);
        digestService.changeZone(chatId, com.worldatlas.bot.service.TimeZones.parse(timezone));
        out.put("ok", true);
        return out;
    }

    private static boolean onEarth(Number lat, Number lon) {
        return Math.abs(lat.doubleValue()) <= 90 && Math.abs(lon.doubleValue()) <= 180;
    }

    /** Две цифры после запятой: около километра, точнее дом знать незачем. */
    private static double rounded(Number value) {
        return Math.round(value.doubleValue() * 100) / 100.0;
    }

    // ========== ТОЧКА НА КАРТЕ ==========
    @GetMapping("/geo/point")
    public Map<String, Object> point(@RequestParam double lat, @RequestParam double lon,
                                     @RequestParam(required = false) String initData) {
        Long chatId = resolveChatId(initData);
        if (chatId == null || !onEarth(lat, lon) || !rateLimitService.checkGlobalRateLimit(chatId)) {
            return Map.of("ok", false);
        }
        double la = rounded(lat);
        double lo = rounded(lon);
        return Map.of("ok", true, "name", geoService.placeNameAt(la, lo, langOf(chatId)),
            "timezone", geoService.zoneAt(la, lo));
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
        String zone = customCityService.zoneFor(chatId, key, userService.getUser(chatId));
        if (zone == null) { out.put("ok", false); out.put("error", "city_not_found"); return out; }
        if ("all".equals(days)) days = "mon,tue,wed,thu,fri,sat,sun";
        if (!ReminderScheduler.validateDays(days)) { out.put("ok", false); out.put("error", "bad_days"); return out; }
        if (text != null && text.length() > 500) text = text.substring(0, 500);
        if (!reminderService.createReminder(chatId, key.trim().toLowerCase(), time, text == null ? "" : text, days, zone)) {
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
        if (name.isEmpty() || timezone == null || !timezone.matches("[+](0?\\d|1[0-4])|-(0?\\d|1[0-2])")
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
        User current = userService.getUser(chatId);
        if ("ru".equals(lang) || "en".equals(lang)) {
            User before = userService.getUser(chatId);
            boolean changed = before != null && !lang.equals(before.getLanguage());
            userService.setLanguage(chatId, lang);
            var bot = com.worldatlas.bot.config.BotConfig.getBot();
            if (changed && bot != null) bot.languageChanged(chatId, lang);
        }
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

    // ========== ИНФОРМАЦИЯ О ГОРОДЕ ==========
    @GetMapping("/city/info")
    public Map<String, Object> cityInfo(@RequestParam String key,
                                       @RequestParam(defaultValue = "false") boolean details,
                                       @RequestParam(required = false) String initData) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = resolveChatId(initData);
        String lang = chatId != null ? langOf(chatId) : "ru";
        
        if (chatId == null) { out.put("ok", false); return out; }
        City own = customAsCity(chatId, key);
        User me = userService.getUser(chatId);
        // дом с карты может называться так, как в базе городов ничего не называется
        if (own == null && me != null && me.getHomeTimezone() != null && key.equalsIgnoreCase(me.getHomeCity())) {
            own = cityService.homeCity(me);
        }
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
                boolean custom = customAsCity(chatId, key) != null;
                boolean point = user.getHomeLat() != null && user.getHomeLon() != null
                    && c.getName().equalsIgnoreCase(user.getHomeCity());
                Map<String, Object> w = point ? weatherService.getWeatherAt(user.getHomeLat(), user.getHomeLon(), lang)
                    : custom ? null : weatherService.getWeather(c.getName(), lang);
                if (custom && !point) {
                    // у своего города нет места на карте, погоды у него быть не может
                } else if (w == null) {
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

    // ========== ДВА ФОТО ДЛЯ КАРТОЧКИ ГОРОДА ==========
    @GetMapping("/city/pictures")
    public Map<String, Object> getCityPictures(@RequestParam String city, @RequestParam(required = false) String initData) {
        Map<String, Object> out = new HashMap<>();
        Long chatId = resolveChatId(initData);
        if (chatId == null || overLimit(chatId)) { out.put("ok", false); return out; }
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
