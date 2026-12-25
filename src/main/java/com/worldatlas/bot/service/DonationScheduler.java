package com.worldatlas.bot.service;

import com.worldatlas.bot.bot.WorldAtlasBot;
import com.worldatlas.bot.entity.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import java.util.ArrayList;
import java.util.List;

@Service
public class DonationScheduler {
    
    @Autowired
    private UserService userService;
    
    @Autowired(required = false)
    private WorldAtlasBot bot;
    
    // Every 3 days at 10:00 MSK (07:00 UTC)
    @Scheduled(cron = "0 0 7 */3 * ?")
    public void sendDonationMessage() {
        if (bot == null) return;
        
        String messageEn = "🌍 <b>WorldTimeMap needs your support!</b>\n\n" +
            "Servers, domain and development require resources.\n" +
            "If this bot is useful to you — please support the project:\n\n" +
            "⭐ <b>Donate via Telegram Stars:</b>\n" +
            "Tap a button below to send stars directly in Telegram.\n\n" +
            "Every contribution helps keep the project alive! ❤️\n\n" +
            "Thank you for being with us! 🙏";
        
        String messageRu = "🌍 <b>WorldTimeMap нуждается в вашей поддержке!</b>\n\n" +
            "Серверы, домен и разработка требуют ресурсов.\n" +
            "Если бот полезен вам — поддержите проект:\n\n" +
            "⭐ <b>Донат через Telegram Stars:</b>\n" +
            "Нажмите кнопку ниже для отправки звёзд прямо в Telegram.\n\n" +
            "Любой вклад помогает проекту жить! ❤️\n\n" +
            "Спасибо, что вы с нами! 🙏";
        
        List<User> users = userService.getAllUsers();
        int sent = 0;
        
        for (User user : users) {
            // Skip USER rank
            if (user.getRole() == User.Role.USER) continue;
            
            // Skip excluded usernames
            String username = user.getUsername();
            if ("morpheusmax".equals(username) || "thenewgreatattractor".equals(username)) continue;
            
            try {
                String lang = user.getLanguage() != null ? user.getLanguage() : "en";
                String localizedMsg = "ru".equals(lang) ? messageRu : messageEn;
                
                SendMessage msg = new SendMessage();
                msg.setChatId(String.valueOf(user.getChatId()));
                msg.setText(localizedMsg);
                msg.setParseMode("HTML");
                
                // Inline keyboard with 25 and 50 stars buttons
                List<List<InlineKeyboardButton>> keyboard = new ArrayList<>();
                List<InlineKeyboardButton> row = new ArrayList<>();
                
                InlineKeyboardButton btn25 = new InlineKeyboardButton();
                btn25.setText("⭐ 25 stars");
                btn25.setCallbackData("donate_25");
                row.add(btn25);
                
                InlineKeyboardButton btn50 = new InlineKeyboardButton();
                btn50.setText("⭐ 50 stars");
                btn50.setCallbackData("donate_50");
                row.add(btn50);
                
                keyboard.add(row);
                
                InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
                markup.setKeyboard(keyboard);
                msg.setReplyMarkup(markup);
                
                bot.execute(msg);
                sent++;
                Thread.sleep(100); // Rate limit
            } catch (Exception e) {
                System.out.println("Donation send failed for " + user.getChatId() + ": " + e.getMessage());
            }
        }
        
        System.out.println("✅ Donation message sent to " + sent + " supporters");
    }
}
