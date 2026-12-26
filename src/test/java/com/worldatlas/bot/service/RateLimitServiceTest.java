package com.worldatlas.bot.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RateLimitServiceTest {
    @Test
    void limitIsLiftedAfterAMinute() {
        RateLimitService limits = new RateLimitService();
        for (int i = 0; i < 30; i++) assertTrue(limits.allow(1L, 1000));
        assertFalse(limits.allow(1L, 2000));
        assertTrue(limits.allow(2L, 2000));
        assertTrue(limits.allow(1L, 61000));
    }
}
