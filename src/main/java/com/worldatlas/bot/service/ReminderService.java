package com.worldatlas.bot.service;

import com.worldatlas.bot.entity.Reminder;
import com.worldatlas.bot.repository.ReminderRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Optional;

@Service
public class ReminderService {
    
    @Autowired
    private ReminderRepository reminderRepository;
    
    // список напоминалок в памяти: планировщик не будит базу каждую минуту
    private volatile List<Reminder> cache;

    public boolean hasReminder(Long chatId) {
        return reminderRepository.findByChatId(chatId).isPresent();
    }
    
    public synchronized void createReminder(Long chatId, String cityName, String time, String text, String days) {
        System.out.println("=== CREATING REMINDER ===");
        System.out.println("Chat ID: " + chatId);
        System.out.println("City: " + cityName);
        System.out.println("Time: " + time);
        System.out.println("Text: " + text);
        System.out.println("Days: " + days);
        
        // у пользователя одна напоминалка: обновляем существующую
        Reminder reminder = reminderRepository.findByChatId(chatId).orElseGet(Reminder::new);
        reminder.setChatId(chatId);
        reminder.setCityName(cityName);
        reminder.setTime(time);
        reminder.setText(text);
        reminder.setDays(days);
        reminderRepository.save(reminder);
        cache = null;
    }

    public synchronized void deleteReminder(Long chatId) {
        // findByChatId + delete: транзакция закрывается до сброса кэша
        reminderRepository.findByChatId(chatId).ifPresent(reminderRepository::delete);
        cache = null;
        System.out.println("🗑️ Reminder deleted for chatId: " + chatId);
    }
    
    public Optional<Reminder> getReminder(Long chatId) {
        return reminderRepository.findByChatId(chatId);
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
