package com.worldatlas.bot.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Новая версия: пока выключена, ею пользуется только владелец. Состояние хранится в базе. */
@Service
public class FeatureFlagService {
    private final JdbcTemplate jdbc;
    private volatile Boolean global;

    public FeatureFlagService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean isNewVersion(Long chatId) {
        return (chatId != null && chatId == UserService.MAIN_ADMIN_ID) || isGlobalEnabled();
    }

    public boolean isGlobalEnabled() {
        Boolean value = global;
        if (value == null) {
            value = Boolean.TRUE.equals(jdbc.queryForObject(
                "select enabled from app_flags where name = 'new_version'", Boolean.class));
            global = value;
        }
        return value;
    }

    public void setGlobal(boolean enabled) {
        jdbc.update("update app_flags set enabled = ? where name = 'new_version'", enabled);
        global = enabled;
    }
}
