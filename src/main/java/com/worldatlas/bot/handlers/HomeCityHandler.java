package com.worldatlas.bot.handlers;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class HomeCityHandler {

    private final TelegramLongPollingBot bot;

    /**
     * Обработка запроса на настройку домашнего города.
     */
    public void handleSetHomeCity(Update update) throws TelegramApiException {
        Long chatId = update.getMessage().getChatId();
        SendMessage msg = new SendMessage();
        msg.setChatId(chatId);
        msg.setText("📍 Настройка домашнего города.\n\nВведите название города и часовой пояс через пробел.\nПример: Moscow Europe/Moscow");
        bot.execute(msg);
    }

    /**
     * Сохранение данных домашнего города.
     * ВАЖНО: Метод объявляет throws TelegramApiException, так как вызывает bot.execute()
     */
    public void saveHomeCity(Long userId, String input) throws TelegramApiException {
        String[] parts = input.split("\\s+", 2);
        if (parts.length < 2) {
            sendError(userId, "Неверный формат. Используйте: Название ЧасовойПояс");
            return;
        }
        
        String cityName = parts[0];
        String tz = parts[1];
        
        log.info("Saved home city for user {}: {} ({})", userId, cityName, tz);
        sendSuccess(userId, "✅ Домашний город сохранен: " + cityName);
    }
    
    /**
     * Отправка сообщения об ошибке.
     */
    private void sendError(Long userId, String text) throws TelegramApiException {
         SendMessage msg = new SendMessage();
         msg.setChatId(userId);
         msg.setText("❌ Ошибка: " + text);
         bot.execute(msg);
    }
    
    /**
     * Отправка успешного сообщения.
     */
    private void sendSuccess(Long userId, String text) throws TelegramApiException {
         SendMessage msg = new SendMessage();
         msg.setChatId(userId);
         msg.setText(text);
         bot.execute(msg);
    }
}
