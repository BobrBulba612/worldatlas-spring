package com.worldatlas.bot.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.worldatlas.bot.entity.User;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;

/**
 * Вход в приложение для компьютера: бот выдаёт одноразовый код, приложение меняет его на постоянный ключ.
 * Ключ приходит в поле initData с приставкой «desk:».
 */
@Service
public class DesktopAuth {
    private static final String PREFIX = "desk:";
    private static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final JdbcTemplate jdbc;
    private final TelegramAuth telegram;
    private final UserService users;
    private final SecureRandom random = new SecureRandom();
    private final Cache<String, Long> codes = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(5)).maximumSize(10_000).build();

    public DesktopAuth(JdbcTemplate jdbc, TelegramAuth telegram, UserService users) {
        this.jdbc = jdbc;
        this.telegram = telegram;
        this.users = users;
    }

    public static boolean isDesktop(String initData) {
        return initData != null && initData.startsWith(PREFIX);
    }

    /** Новый код отменяет прежний код этого человека. */
    public String newCode(long chatId) {
        codes.asMap().values().removeIf(id -> id == chatId);
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 8; i++) code.append(LETTERS.charAt(random.nextInt(LETTERS.length())));
        codes.put(code.toString(), chatId);
        return code.toString();
    }

    /** Ключ для приложения или null, если код неверный, просрочен или уже использован. */
    public String login(String code) {
        if (code == null) return null;
        Long chatId = codes.asMap().remove(code.replaceAll("[^A-Za-z0-9]", "").toUpperCase());
        return chatId == null ? null : session(chatId);
    }

    /** Новый постоянный ключ для этого аккаунта. */
    public String session(long chatId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = HexFormat.of().formatHex(bytes);
        jdbc.update("insert into desktop_sessions (token_hash, chat_id) values (?, ?)", hash(token), chatId);
        return token;
    }

    public void logout(long chatId) {
        codes.asMap().values().removeIf(id -> id == chatId);
        jdbc.update("delete from desktop_sessions where chat_id = ?", chatId);
    }

    /** Тот же ответ, что у TelegramAuth, но понимает и ключ приложения. */
    public TelegramAuth.Profile profile(String initData) {
        if (!isDesktop(initData)) return telegram.profile(initData);
        List<Long> ids = jdbc.queryForList("select chat_id from desktop_sessions where token_hash = ?",
            Long.class, hash(initData.substring(PREFIX.length())));
        User user = ids.isEmpty() ? null : users.getUser(ids.get(0));
        // вход сотрудника действует 30 дней: у ключа на компьютере права админ-панели
        if (user != null && (user.getRole() != User.Role.USER || UserService.MAIN_ADMIN_ID.equals(user.getChatId()))
                && jdbc.queryForObject("select count(*) from desktop_sessions where token_hash = ? and created_at > ?",
                    Integer.class, hash(initData.substring(PREFIX.length())),
                    java.sql.Timestamp.from(java.time.Instant.now().minus(Duration.ofDays(30)))) == 0) return null;
        return user == null ? null : new TelegramAuth.Profile(user.getChatId(), user.getUsername(),
            user.getFirstName(), user.getLastName());
    }

    // ---------- пароли аккаунтов приложения ----------
    private static final int ITERATIONS = 120_000;

    public static boolean goodPassword(String password) {
        return password != null && password.length() >= 8 && password.length() <= 72;
    }

    public void setPassword(long chatId, String password) {
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        String value = HexFormat.of().formatHex(salt) + ":" + HexFormat.of().formatHex(derive(password, salt));
        jdbc.update("delete from app_passwords where chat_id = ?", chatId);
        jdbc.update("insert into app_passwords (chat_id, hash) values (?, ?)", chatId, value);
    }

    public boolean hasPassword(long chatId) {
        return stored(chatId) != null;
    }

    public boolean checkPassword(long chatId, String password) {
        String value = stored(chatId);
        if (value == null || password == null || password.length() > 72) return false;
        String[] parts = value.split(":");
        return MessageDigest.isEqual(derive(password, HexFormat.of().parseHex(parts[0])), HexFormat.of().parseHex(parts[1]));
    }

    /** Выйти на всех устройствах, кроме текущего. */
    public void logoutOthers(long chatId, String initData) {
        jdbc.update("delete from desktop_sessions where chat_id = ? and token_hash <> ?",
            chatId, hash(initData.substring(PREFIX.length())));
    }

    private String stored(long chatId) {
        List<String> found = jdbc.queryForList("select hash from app_passwords where chat_id = ?", String.class, chatId);
        return found.isEmpty() ? null : found.get(0);
    }

    private static byte[] derive(String password, byte[] salt) {
        try {
            return javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new javax.crypto.spec.PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256))
                .getEncoded();
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
