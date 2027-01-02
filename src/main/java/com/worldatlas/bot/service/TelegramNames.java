package com.worldatlas.bot.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.worldatlas.bot.config.BotConfig;
import com.worldatlas.bot.entity.User;
import org.telegram.telegrambots.meta.api.methods.groupadministration.GetChat;
import org.telegram.telegrambots.meta.api.objects.Chat;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Актуальные имя и юзернейм прямо из Telegram: в базе они появляются только после сообщения боту
 * и могут устареть. В базу ничего не пишем.
 */
public final class TelegramNames {
    private TelegramNames() {}

    private record Name(String username, String firstName) {}

    private static final Cache<Long, Name> CACHE = Caffeine.newBuilder()
        .maximumSize(5000).expireAfterWrite(30, TimeUnit.MINUTES).build();

    private static final ExecutorService POOL = Executors.newFixedThreadPool(8, r -> {
        Thread t = new Thread(r, "tg-names");
        t.setDaemon(true);
        return t;
    });

    private static Name fetch(Long chatId) {
        // у аккаунтов приложения в Telegram ничего нет
        if (UserService.isApp(chatId)) return null;
        Name known = CACHE.getIfPresent(chatId);
        if (known != null) return known;
        var bot = BotConfig.getBot();
        if (bot == null) return null;
        try {
            Chat chat = bot.execute(GetChat.builder().chatId(String.valueOf(chatId)).build());
            Name name = new Name(chat.getUserName(), chat.getFirstName());
            CACHE.put(chatId, name);
            return name;
        } catch (Exception e) {
            return null;
        }
    }

    /** Заранее и параллельно спрашивает имена для списка; ждёт не дольше четырёх секунд. */
    public static void prefetch(Collection<Long> chatIds) {
        List<Callable<Object>> tasks = chatIds.stream()
            .<Callable<Object>>map(id -> () -> fetch(id)).toList();
        try {
            POOL.invokeAll(tasks, 4, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public static String username(Long chatId, User stored) {
        Name now = fetch(chatId);
        String value = now != null ? now.username() : stored == null ? null : stored.getUsername();
        return value == null || value.isBlank() ? null : value;
    }

    public static String firstName(Long chatId, User stored) {
        Name now = fetch(chatId);
        String value = now != null && now.firstName() != null ? now.firstName()
            : stored == null ? null : stored.getFirstName();
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** @username, а если его у человека нет, то имя с пометкой. */
    public static String label(Long chatId, User stored) {
        String username = username(chatId, stored);
        if (username != null) return "@" + username + (UserService.isApp(chatId) ? " (app)" : "");
        String name = firstName(chatId, stored);
        return name != null ? name + " (без юзернейма)" : "Аккаунт недоступен";
    }
}
