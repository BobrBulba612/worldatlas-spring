package com.worldatlas.bot.service;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Разбор часового пояса, введённого человеком: Asia/Novosibirsk, UTC+7, +05:30, 7. */
public final class TimeZones {
    private static final Pattern OFFSET =
        Pattern.compile("(?i)(?:UTC|GMT)?\\s*([+\\-−])?\\s*(\\d{1,2})(?::(\\d{2}))?");

    private TimeZones() {}

    /** Пояс или null, если разобрать не удалось. */
    public static ZoneId parse(String value) {
        if (value == null || value.isBlank()) return null;
        String text = value.trim();
        try {
            Matcher m = OFFSET.matcher(text);
            if (m.matches()) {
                int sign = "-".equals(m.group(1)) || "−".equals(m.group(1)) ? -1 : 1;
                int hours = Integer.parseInt(m.group(2));
                int minutes = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
                return ZoneId.ofOffset("UTC", ZoneOffset.ofHoursMinutes(sign * hours, sign * minutes));
            }
            return ZoneId.of(text);
        } catch (Exception e) {
            return null;
        }
    }
}
