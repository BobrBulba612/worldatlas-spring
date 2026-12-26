package com.worldatlas.bot.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class TimeZonesTest {
    private static int seconds(String value) {
        return TimeZones.parse(value).getRules().getOffset(Instant.parse("2026-01-01T00:00:00Z")).getTotalSeconds();
    }

    @Test
    void understandsWhatPeopleType() {
        assertEquals(7 * 3600, seconds("7"));
        assertEquals(7 * 3600, seconds("+7:00"));
        assertEquals(7 * 3600, seconds("UTC+7"));
        assertEquals(-3 * 3600, seconds("-3"));
        assertEquals(5 * 3600 + 1800, seconds("+05:30"));
        assertEquals(7 * 3600, seconds("Asia/Novosibirsk"));
    }

    @Test
    void rejectsNonsense() {
        assertNull(TimeZones.parse("abc"));
        assertNull(TimeZones.parse(""));
        assertNull(TimeZones.parse("+99"));
    }
}
