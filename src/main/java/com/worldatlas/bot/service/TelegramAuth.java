package com.worldatlas.bot.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Проверка подписи Telegram Mini App (initData). */
@Component
public class TelegramAuth {
    private static final long MAX_AGE_SECONDS = 24 * 60 * 60;

    private final String botToken;

    public TelegramAuth(@Value("${telegram.bot.token}") String botToken) {
        this.botToken = botToken;
    }

    /** Кто открыл мини-приложение: эти поля Telegram подписывает вместе с ID. */
    public record Profile(Long id, String username, String firstName, String lastName) {}

    private static final ObjectMapper JSON = new ObjectMapper();

    /** @return ID пользователя или null, если подпись неверна или устарела */
    public Long verify(String initData) {
        Profile p = profile(initData);
        return p == null ? null : p.id();
    }

    /** @return профиль из подписанных данных или null, если подпись неверна или устарела */
    public Profile profile(String initData) {
        if (initData == null || initData.isEmpty()) return null;
        try {
            Map<String, String> params = new TreeMap<>();
            for (String pair : initData.split("&")) {
                int i = pair.indexOf('=');
                if (i > 0) params.put(URLDecoder.decode(pair.substring(0, i), StandardCharsets.UTF_8),
                                      URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8));
            }
            String hash = params.remove("hash");
            if (hash == null) return null;
            String check = params.entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining("\n"));
            byte[] secret = hmac("WebAppData".getBytes(StandardCharsets.UTF_8), botToken);
            String calc = HexFormat.of().formatHex(hmac(secret, check));
            if (!MessageDigest.isEqual(calc.getBytes(StandardCharsets.UTF_8),
                                       hash.getBytes(StandardCharsets.UTF_8))) return null;
            long authDate = Long.parseLong(params.getOrDefault("auth_date", "0"));
            if (System.currentTimeMillis() / 1000 - authDate > MAX_AGE_SECONDS) return null;
            JsonNode user = JSON.readTree(params.getOrDefault("user", "{}"));
            if (!user.path("id").canConvertToLong()) return null;
            return new Profile(user.path("id").asLong(), field(user, "username"),
                field(user, "first_name"), field(user, "last_name"));
        } catch (Exception e) {
            return null;
        }
    }

    private static String field(JsonNode user, String name) {
        return user.hasNonNull(name) ? user.get(name).asText() : null;
    }

    private static byte[] hmac(byte[] key, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }
}
