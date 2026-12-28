package com.worldatlas.bot;

import com.worldatlas.bot.entity.ChatMessage;
import com.worldatlas.bot.entity.Reminder;
import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.service.UserDataService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * На настоящем PostgreSQL (в GitHub Actions): миграции применяются, таблицы совпадают
 * с классами (ddl-auto=validate), удаление данных ничего не оставляет.
 */
@EnabledIfEnvironmentVariable(named = "TEST_DATABASE_URL", matches = ".+")
@DataJpaTest(properties = {
    "spring.datasource.url=${TEST_DATABASE_URL}",
    "spring.datasource.driverClassName=org.postgresql.Driver",
    "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(UserDataService.class)
class SchemaAndDataTest {

    @Autowired
    private UserDataService data;

    @Autowired
    private TestEntityManager em;

    private User person(long id, User.Role role, boolean banned) {
        User user = new User(id, "nick", "Name", null, "ru", "24", "омск", true, true, true, true, false,
            role, banned, new HashSet<>(Set.of("москва")), null, 1, null, null, null);
        em.persist(user);
        Reminder reminder = new Reminder();
        reminder.setChatId(id);
        reminder.setCityName("москва");
        reminder.setTime("09:00");
        em.persist(reminder);
        em.persist(new ChatMessage(id, false, "вопрос", null));
        em.flush();
        return user;
    }

    @Test
    void exportThenDelete() {
        person(1L, User.Role.USER, false);
        String file = data.export(1L, false);
        assertTrue(file.contains("москва"));
        assertTrue(file.contains("вопрос"));

        data.delete(1L);
        em.flush();
        em.clear();

        assertNull(em.find(User.class, 1L));
        assertFalse(data.export(1L, false).contains("вопрос"));
    }

    @Test
    void banSurvivesDeletion() {
        person(2L, User.Role.USER, true);
        data.delete(2L);
        em.flush();
        em.clear();

        User left = em.find(User.class, 2L);
        assertTrue(left.isBanned());
        assertNull(left.getUsername());
        assertTrue(left.getFavorites().isEmpty());
    }
}
