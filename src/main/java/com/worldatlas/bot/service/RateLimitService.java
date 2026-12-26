package com.worldatlas.bot.service;

import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Не больше заданного числа запросов от одного человека в минуту. */
@Service
public class RateLimitService {
    private static final int GLOBAL_LIMIT = 30;
    private static final long WINDOW_MS = 60_000;

    private record Window(long start, int count) {}

    private final Map<Long, Window> windows = new ConcurrentHashMap<>();

    public boolean checkGlobalRateLimit(Long chatId) {
        return allow(chatId, System.currentTimeMillis());
    }

    boolean allow(Long chatId, long now) {
        Window window = windows.compute(chatId, (id, old) ->
            old == null || now - old.start() >= WINDOW_MS
                ? new Window(now, 1)
                : new Window(old.start(), old.count() + 1));
        return window.count() <= GLOBAL_LIMIT;
    }
}
