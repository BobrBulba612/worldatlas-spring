package com.worldatlas.bot.controller;

import com.worldatlas.bot.bot.WorldAtlasBot;
import com.worldatlas.bot.service.TelegramAuth;
import com.worldatlas.bot.service.UserService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Консоль: только главный владелец и только из Telegram (ключ приложения не подходит). */
@RestController
@RequestMapping("/api")
public class ConsoleController {
    private final TelegramAuth auth;
    private final ObjectProvider<WorldAtlasBot> bot;

    public ConsoleController(TelegramAuth auth, ObjectProvider<WorldAtlasBot> bot) {
        this.auth = auth;
        this.bot = bot;
    }

    @PostMapping("/console")
    public Map<String, Object> run(@RequestBody Map<String, Object> body) {
        TelegramAuth.Profile who = auth.profile((String) body.get("initData"));
        WorldAtlasBot worldBot = bot.getIfAvailable();
        if (who == null || !UserService.MAIN_ADMIN_ID.equals(who.id()) || worldBot == null) return Map.of("ok", false);
        String text = body.get("text") instanceof String t && !t.isBlank() ? t.trim() : null;
        String data = body.get("data") instanceof String d ? d : null;
        if (text == null && data == null) return Map.of("ok", false);
        try {
            return Map.of("ok", true, "replies",
                worldBot.runConsole(text, data, who.username(), who.firstName(), who.lastName()));
        } catch (Exception e) {
            return Map.of("ok", false, "error", e.getClass().getSimpleName());
        }
    }
}
