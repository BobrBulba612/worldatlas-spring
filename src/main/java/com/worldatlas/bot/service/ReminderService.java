package com.worldatlas.bot.service;

import com.worldatlas.bot.entity.Reminder;
import com.worldatlas.bot.repository.ReminderRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class ReminderService {

    public static final int MAX_PER_USER = 10;

    @Autowired
    private ReminderRepository reminderRepository;

    // список напоминалок в памяти: планировщик не будит базу каждую минуту
    private volatile List<Reminder> cache;

    /** Перечитать напоминания из базы (после удаления данных человека). */
    public synchronized void forgetCache() {
        cache = null;
    }

    public List<Reminder> list(Long chatId) {
        return reminderRepository.findByChatIdOrderByTimeAsc(chatId);
    }

    public boolean canAdd(Long chatId) {
        return list(chatId).size() < MAX_PER_USER;
    }

    /** false — достигнут предел напоминалок. */
    public synchronized boolean createReminder(Long chatId, String cityName, String time, String text, String days, String zone) {
        if (!canAdd(chatId)) return false;
        Reminder reminder = new Reminder();
        reminder.setChatId(chatId);
        reminder.setCityName(cityName);
        reminder.setTime(time);
        reminder.setText(text);
        reminder.setDays(days);
        reminder.setTimeZone(zone);
        reminderRepository.save(reminder);
        cache = null;
        return true;
    }

    /** Свой город переименовали или сменили ему пояс: напоминалки идут за ним. */
    public synchronized void retarget(Long chatId, String oldName, String newName, String zone) {
        for (Reminder reminder : list(chatId)) {
            if (reminder.getCityName().equalsIgnoreCase(oldName)) {
                reminder.setCityName(newName);
                reminder.setTimeZone(zone);
                reminderRepository.save(reminder);
                cache = null;
            }
        }
    }

    /** Удаляет только напоминалку самого пользователя. */
    public synchronized boolean delete(Long chatId, Long id) {
        for (Reminder reminder : list(chatId)) {
            if (reminder.getId().equals(id)) {
                reminderRepository.delete(reminder);
                cache = null;
                return true;
            }
        }
        return false;
    }

    public synchronized List<Reminder> getAllReminders() {
        List<Reminder> reminders = cache;
        if (reminders == null) {
            reminders = reminderRepository.findAll();
            cache = reminders;
        }
        return reminders;
    }
}
