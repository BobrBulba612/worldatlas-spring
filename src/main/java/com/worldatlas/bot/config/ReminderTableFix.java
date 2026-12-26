package com.worldatlas.bot.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Раньше у человека могла быть только одна напоминалка: на chat_id стояло ограничение уникальности.
 * Hibernate (ddl-auto=update) старые ограничения не удаляет, поэтому снимаем его сами.
 */
@Component
public class ReminderTableFix implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ReminderTableFix.class);

    static final String FIND =
        "select tc.constraint_name from information_schema.table_constraints tc " +
        "join information_schema.constraint_column_usage ccu " +
        "on ccu.constraint_name = tc.constraint_name and ccu.table_schema = tc.table_schema " +
        "where tc.constraint_type = 'UNIQUE' and lower(tc.table_name) = 'reminders' " +
        "and lower(ccu.column_name) = 'chat_id'";

    private final JdbcTemplate jdbc;

    public ReminderTableFix(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            List<String> names = jdbc.queryForList(FIND, String.class);
            for (String name : names) {
                jdbc.execute("alter table reminders drop constraint \"" + name + "\"");
                log.info("Снято ограничение {}: теперь можно несколько напоминалок", name);
            }
        } catch (Exception e) {
            log.error("Не удалось снять ограничение на напоминалки: {}", e.getMessage());
        }
    }
}
