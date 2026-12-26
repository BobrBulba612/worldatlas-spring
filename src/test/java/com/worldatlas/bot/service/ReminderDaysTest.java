package com.worldatlas.bot.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ReminderDaysTest {
    @Test
    void daysAreShownInOrderInBothLanguages() {
        assertEquals("Mon, Wed", ReminderScheduler.daysText("ср,пн", true));
        assertEquals("Пн, Пт", ReminderScheduler.daysText("mon, fri", false));
        assertEquals("every day", ReminderScheduler.daysText("all", true));
        assertEquals("каждый день", ReminderScheduler.daysText("mon,tue,wed,thu,fri,sat,sun", false));
    }
}
