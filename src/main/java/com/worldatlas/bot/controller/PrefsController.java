package com.worldatlas.bot.controller;

import com.worldatlas.bot.service.DesktopAuth;
import com.worldatlas.bot.service.TelegramAuth;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Читает и сохраняет оформление. Без поля data только читает. */
@RestController
@RequestMapping("/api")
public class PrefsController {
    private final DesktopAuth auth;
    private final JdbcTemplate jdbc;

    public PrefsController(DesktopAuth auth, JdbcTemplate jdbc) {
        this.auth = auth;
        this.jdbc = jdbc;
    }

    /** Приложения проверяют, доступен ли сервер. */
    @org.springframework.web.bind.annotation.GetMapping("/ping")
    public Map<String, Object> ping() {
        return Map.of("ok", true);
    }

    @PostMapping("/prefs")
    public Map<String, Object> prefs(@RequestBody Map<String, Object> body) {
        TelegramAuth.Profile who = auth.profile((String) body.get("initData"));
        if (who == null) return Map.of("ok", false);
        long chatId = who.id();
        if (body.get("data") instanceof String data && data.length() <= 8000
                && jdbc.update("update user_prefs set data = ? where chat_id = ?", data, chatId) == 0) {
            jdbc.update("insert into user_prefs (chat_id, data) values (?, ?)", chatId, data);
        }
        if (body.get("image") instanceof String image && image.startsWith("data:image/") && image.length() <= 3_000_000) {
            jdbc.update("update user_prefs set image = ? where chat_id = ?", image, chatId);
        }
        if (Boolean.TRUE.equals(body.get("wantImage"))) {
            List<String> images = jdbc.queryForList("select image from user_prefs where chat_id = ?", String.class, chatId);
            String image = images.isEmpty() ? null : images.get(0);
            return Map.of("ok", true, "image", image == null ? "" : image);
        }
        List<String> saved = jdbc.queryForList("select data from user_prefs where chat_id = ?", String.class, chatId);
        return Map.of("ok", true, "data", saved.isEmpty() ? "" : saved.get(0));
    }
}
