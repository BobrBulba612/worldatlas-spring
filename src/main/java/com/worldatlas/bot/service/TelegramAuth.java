package com.worldatlas.bot.service;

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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Проверка подписи Telegram Mini App (initData). */
@Component
public class TelegramAuth {
    private static final long MAX_AGE_SECONDS = 24 * 60 * 60;
    private static final Pattern USER_ID = Pattern.compile("\\{\\s*\"id\"\\s*:\\s*(\\d+)");

    private final String botToken;

    public TelegramAuth(@Value("${telegram.bot.token}") String botToken) {
        this.botToken = botToken;
    }

    /** @return ID пользователя или null, если подпись неверна или устарела */
    public Long verify(String initData) {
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
            Matcher m = USER_ID.matcher(params.getOrDefault("user", ""));
            return m.find() ? Long.parseLong(m.group(1)) : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] hmac(byte[] key, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }
}
