package com.worldatlas.bot.service;

import com.worldatlas.bot.bot.WorldAtlasBot;
import com.worldatlas.bot.config.BotConfig;
import com.worldatlas.bot.entity.City;
import com.worldatlas.bot.entity.Digest;
import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.repository.DigestRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Раз в день присылает время и погоду в избранных городах. */
@Service
public class DigestService {
    private static final int MAX_CITIES = 8;

    private final DigestRepository repository;
    private final UserService userService;
    private final CityService cityService;
    private final WeatherService weatherService;
    private final CustomCityService customCityService;
    // подписки держим в памяти, чтобы не будить базу каждые полминуты
    private final Map<Long, Digest> digests = new ConcurrentHashMap<>();

    public DigestService(DigestRepository repository, UserService userService,
                         CityService cityService, WeatherService weatherService,
                         CustomCityService customCityService) {
        this.repository = repository;
        this.userService = userService;
        this.cityService = cityService;
        this.weatherService = weatherService;
        this.customCityService = customCityService;
    }

    @PostConstruct
    void load() {
        try {
            repository.findAll().forEach(d -> digests.put(d.getChatId(), d));
        } catch (Exception e) {
            System.out.println("⚠️ Digests not loaded: " + e.getMessage());
        }
    }

    public String timeOf(Long chatId) {
        Digest d = digests.get(chatId);
        return d == null ? null : d.getSendAt();
    }

    public void subscribe(Long chatId, LocalTime time, ZoneId zone) {
        ZonedDateTime now = ZonedDateTime.now(zone);
        // если это время сегодня уже прошло, первая сводка придёт завтра
        String lastSent = now.toLocalTime().isBefore(time) ? "" : now.toLocalDate().toString();
        Digest d = new Digest(chatId, time.format(DateTimeFormatter.ofPattern("HH:mm")), zone.getId(), lastSent);
        repository.save(d);
        digests.put(chatId, d);
    }

    public void unsubscribe(Long chatId) {
        if (digests.remove(chatId) != null) repository.deleteById(chatId);
    }

    /** Человек сменил домашний пояс: сводка переезжает вместе с ним. */
    public void changeZone(Long chatId, ZoneId zone) {
        Digest d = digests.get(chatId);
        if (d == null || zone == null) return;
        d.setZone(zone.getId());
        repository.save(d);
    }

    @Scheduled(fixedRate = 30000)
    public void tick() {
        for (Digest d : digests.values()) {
            try {
                ZonedDateTime now = ZonedDateTime.now(ZoneId.of(d.getZone()));
                String today = now.toLocalDate().toString();
                long late = Duration.between(LocalTime.parse(d.getSendAt()), now.toLocalTime()).toMinutes();
                if (today.equals(d.getLastSent()) || late < 0 || late > 30) continue;
                d.setLastSent(today);
                repository.save(d);
                send(d.getChatId());
            } catch (Exception e) {
                System.out.println("⚠️ Digest failed for " + d.getChatId() + ": " + e.getMessage());
            }
        }
    }

    private void send(Long chatId) throws Exception {
        WorldAtlasBot bot = BotConfig.getBot();
        User user = userService.getUser(chatId);
        if (bot == null || user == null || user.isBanned()) return;
        String text = text(user);
        if (text == null) return;
        SendMessage message = new SendMessage();
        message.setChatId(String.valueOf(chatId));
        message.setText(text);
        message.setParseMode("HTML");
        bot.execute(message);
    }

    /** Текст сводки; null, если показывать нечего. */
    private String text(User user) {
        boolean en = "en".equals(user.getLanguage());
        List<String> keys = new ArrayList<>(user.getFavorites());
        if (keys.isEmpty() && user.getHomeCity() != null) keys.add(user.getHomeCity());
        DateTimeFormatter format = DateTimeFormatter.ofPattern("12".equals(user.getTimeFormat()) ? "hh:mm a" : "HH:mm");
        StringBuilder out = new StringBuilder(en ? "☀️ <b>Your cities this morning</b>\n" : "☀️ <b>Утренняя сводка</b>\n");
        int count = 0;
        for (String key : keys) {
            if (count == MAX_CITIES) break;
            // у дома может быть своё название с карты и свой пояс: поиском по базе его не найти
            com.worldatlas.bot.entity.CustomCity own =
                customCityService.findCustomCityByNameAndUserId(user.getChatId(), key);
            City city = own != null
                ? new City(own.getName(), com.worldatlas.bot.service.TimeZones.parse(own.getTimezone()).getId(), "", "")
                : key.equalsIgnoreCase(user.getHomeCity()) ? cityService.homeCity(user) : cityService.findCity(key);
            if (city == null) continue;
            count++;
            out.append("\n<b>").append(escape(cityService.getCityNameLocalized(city, user.getLanguage())))
               .append("</b>  ").append(ZonedDateTime.now(ZoneId.of(city.getTimezone())).format(format));
            Map<String, Object> weather = own != null ? null
                : weatherService.getWeather(city.getName(), user.getLanguage());
            if (weather != null && weather.get("temp") instanceof Number temp) {
                out.append("\n").append(Math.round(temp.doubleValue())).append("°C, ")
                   .append(escape(String.valueOf(weather.get("description"))));
            }
        }
        if (count == 0) return null;
        return out.append(en ? "\n\nTurn off: /digest off" : "\n\nОтключить: /digest off").toString();
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
