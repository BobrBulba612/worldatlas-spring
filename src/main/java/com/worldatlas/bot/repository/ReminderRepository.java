package com.worldatlas.bot.repository;

import com.worldatlas.bot.entity.Reminder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface ReminderRepository extends JpaRepository<Reminder, Long> {
    List<Reminder> findByChatIdOrderByTimeAsc(Long chatId);
}
