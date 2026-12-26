package com.worldatlas.bot;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseCheckTest {
    @Test
    void renderWithoutDatabaseDoesNotStart() {
        assertThrows(IllegalStateException.class, () -> WorldAtlasApplication.requireDatabase("true", null, ""));
    }

    @Test
    void localRunAndConfiguredRenderStart() {
        assertDoesNotThrow(() -> WorldAtlasApplication.requireDatabase(null, null, null));
        assertDoesNotThrow(() -> WorldAtlasApplication.requireDatabase("true", "jdbc:postgresql://host/db", null));
    }
}
