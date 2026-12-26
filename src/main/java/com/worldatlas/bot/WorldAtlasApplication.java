package com.worldatlas.bot;

import org.springframework.boot.SpringApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@EnableScheduling
@SpringBootApplication
public class WorldAtlasApplication {
    public static void main(String[] args) {
        requireDatabase(System.getenv("RENDER"), System.getenv("DATABASE_URL"), System.getenv("SPRING_DATASOURCE_URL"));
        SpringApplication.run(WorldAtlasApplication.class, args);
    }

    /** На Render диск временный: без настоящей базы данные пропали бы при перезапуске. */
    static void requireDatabase(String render, String databaseUrl, String springUrl) {
        boolean missing = (databaseUrl == null || databaseUrl.isBlank()) && (springUrl == null || springUrl.isBlank());
        if (render != null && missing) {
            throw new IllegalStateException("DATABASE_URL не задан. Добавьте его в Render → Environment.");
        }
    }
}
