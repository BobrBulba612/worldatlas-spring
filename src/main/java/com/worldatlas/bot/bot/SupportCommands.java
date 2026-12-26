package com.worldatlas.bot.bot;

import org.telegram.telegrambots.meta.api.objects.webapp.WebAppInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import lombok.extern.slf4j.Slf4j;
import com.worldatlas.bot.entity.City;
import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.service.CityService;
import com.worldatlas.bot.service.LocalizationService;
import com.worldatlas.bot.service.TimeService;
import com.worldatlas.bot.service.CustomCityService;
import com.worldatlas.bot.service.SupportService;
import com.worldatlas.bot.service.LandmarkService;
import org.telegram.telegrambots.meta.api.methods.menubutton.SetChatMenuButton;
import org.telegram.telegrambots.meta.api.objects.menubutton.MenuButtonWebApp;
import com.worldatlas.bot.entity.SupportMessage;
import com.worldatlas.bot.service.ReminderService;
import com.worldatlas.bot.service.ReminderScheduler;
import com.worldatlas.bot.entity.CustomCity;
import com.worldatlas.bot.entity.Reminder;
import com.worldatlas.bot.service.UserService;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.bots.DefaultBotOptions;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.groupadministration.GetChatMember;
import org.telegram.telegrambots.meta.api.objects.chatmember.ChatMember;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.inlinequery.InlineQuery;
import org.telegram.telegrambots.meta.api.objects.inlinequery.inputmessagecontent.InputTextMessageContent;
import org.telegram.telegrambots.meta.api.objects.inlinequery.result.InlineQueryResult;
import org.telegram.telegrambots.meta.api.objects.inlinequery.result.InlineQueryResultArticle;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.api.methods.AnswerInlineQuery;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.telegram.telegrambots.meta.api.methods.commands.SetMyCommands;
import org.telegram.telegrambots.meta.api.objects.commands.BotCommand;
import org.telegram.telegrambots.meta.api.objects.commands.scope.BotCommandScopeDefault;
import org.telegram.telegrambots.meta.api.objects.commands.scope.BotCommandScopeAllPrivateChats;
import com.worldatlas.bot.service.TelegramRetryService;
import com.worldatlas.bot.service.RateLimitService;
import org.springframework.beans.factory.annotation.Value;

import static com.worldatlas.bot.bot.WorldAtlasBot.*;

/** Поддержка, ответы на обращения и вопросы по оплате. */
class SupportCommands extends BotModule {
    SupportCommands(WorldAtlasBot bot) {
        super(bot);
    }

    boolean handleReply(long chatId, String text, User user, String lang) {
        // Обработка команды /reply для админа
        if (text.startsWith("/reply ") && chatId == com.worldatlas.bot.service.UserService.MAIN_ADMIN_ID) {
            String rest = text.substring(7).trim();
            int spaceIdx = rest.indexOf(' ');
            if (spaceIdx > 0) {
                try {
                    String idStr = rest.substring(0, spaceIdx);
                    String replyText = rest.substring(spaceIdx + 1).trim();

                    // Пробуем как chatId (прямой ответ пользователю)
                    try {
                        Long targetChatId = Long.parseLong(idStr);
                        User targetUser = userService.getUser(targetChatId);
                        String userLang = targetUser != null ? targetUser.getLanguage() : "ru";

                        SendMessage userMsg = new SendMessage();
                        userMsg.setChatId(targetChatId);
                        userMsg.setText("🤖 " + ("en".equals(userLang) ?
                            "*Support replied:*\n\n" + replyText :
                            "*Поддержка ответила:*\n\n" + replyText));
                        userMsg.setParseMode("Markdown");
                        userMsg.setReplyMarkup(getMainMenuKeyboard(userLang));
                        bot.execute(userMsg);
                        if (targetUser != null) supportService.addToChat(targetChatId, true, replyText);

                        sendMsg(chatId, "✅ Ответ отправлен пользователю " + targetChatId);
                        return true;
                    } catch (NumberFormatException ignored) {}

                    // Пробуем как messageId (из Mini App)
                    try {
                        Long msgId = Long.parseLong(idStr);
                        SupportMessage msg = supportService.getById(msgId);
                        if (msg != null && !msg.isAnswered()) {
                            supportService.answerMessage(msgId, replyText);

                            User targetUser = userService.getUser(msg.getChatId());
                            String userLang = targetUser != null ? targetUser.getLanguage() : "ru";

                            SendMessage userMsg = new SendMessage();
                            userMsg.setChatId(msg.getChatId());
                            userMsg.setText("🤖 " + ("en".equals(userLang) ?
                                "*Support replied:*\n\n" + replyText :
                                "*Поддержка ответила:*\n\n" + replyText));
                            userMsg.setParseMode("Markdown");
                            userMsg.setReplyMarkup(getMainMenuKeyboard(userLang));
                            bot.execute(userMsg);

                            sendMsg(chatId, "✅ Ответ отправлен пользователю " + msg.getChatId());
                        } else {
                            sendMsg(chatId, "❌ Сообщение не найдено или уже отвечено");
                        }
                    } catch (Exception e) {
                        sendMsg(chatId, "❌ Ошибка: " + e.getMessage());
                    }
                } catch (Exception e) {
                    sendMsg(chatId, "❌ Ошибка: " + e.getMessage());
                }
            } else {
                sendMsg(chatId, "Используй:\n`/reply CHAT_ID твой ответ`\nили\n`/reply MSG_ID твой ответ`");
            }
            return true;
        }
        return false;
    }

    boolean handleDialog(long chatId, String text, User user, String lang) {
        // === Режим ожидания сообщения в поддержку ===
        // ПОДДЕРЖКА ПО ПЛАТЕЖАМ (Telegram требует это от ботов, принимающих звёзды)
        if (STATE_WAITING_SUPPORT.equals(userStates.get(chatId)) && text.startsWith("/") && !"/cancel".equals(text)) {
            userStates.remove(chatId);
        }
        if (text.equals("/paysupport")) {
            sendMsg(chatId, "en".equals(lang)
                ? "⭐ <b>Payment support</b>\n\nDescribe the problem in one message:\n/support payment: what happened and when\n\nThe bot creator reviews every request and can return the stars. Telegram support cannot help with purchases made in this bot."
                : "⭐ <b>Вопросы по оплате</b>\n\nОпишите проблему одним сообщением:\n/support оплата: что случилось и когда\n\nСоздатель бота разбирает каждое обращение и может вернуть звёзды. Поддержка Telegram не помогает с платежами в этом боте.");
            return true;
        }
        if (STATE_WAITING_SUPPORT.equals(userStates.get(chatId))) {
            userStates.remove(chatId);
            String question = text.trim();
            if (question.isEmpty() || "/cancel".equals(question)) {
                sendMsg(chatId, "en".equals(lang) ? "Cancelled." : "Отменено.", getMainMenuKeyboard(lang));
                return true;
            }
            if (!supportService.canSendMessage(chatId)) {
                userStates.put(chatId, STATE_WAITING_SUPPORT);
                sendMsg(chatId, "en".equals(lang) ? "\u23f3 Too many messages. Try again in a minute." : "\u23f3 \u0421\u043b\u0438\u0448\u043a\u043e\u043c \u0447\u0430\u0441\u0442\u043e. \u041f\u043e\u043f\u0440\u043e\u0431\u0443\u0439\u0442\u0435 \u0447\u0435\u0440\u0435\u0437 \u043c\u0438\u043d\u0443\u0442\u0443.");
                return true;
            }
            try {
                User sender = userService.getUser(chatId);
                String displayName = sender != null && sender.getFirstName() != null ? sender.getFirstName() : "@" + (sender != null && sender.getUsername() != null ? sender.getUsername() : String.valueOf(chatId));
                SupportMessage msg = supportService.createMessage(chatId, sender != null ? sender.getUsername() : null, question);
                SendMessage adminMsg = new SendMessage();
                adminMsg.setChatId(com.worldatlas.bot.service.UserService.MAIN_ADMIN_ID);
                adminMsg.setText("\ud83c\udd98 <b>\u041e\u0431\u0440\u0430\u0449\u0435\u043d\u0438\u0435 \u0432 \u043f\u043e\u0434\u0434\u0435\u0440\u0436\u043a\u0443 #" + msg.getId() + "</b>\n\n" +
                    "\ud83d\udc64 " + com.worldatlas.bot.service.Html.escape(displayName) + " (<code>" + chatId + "</code>)\n" +
                    "\ud83d\udcac " + com.worldatlas.bot.service.Html.escape(question) + "\n\n" +
                    "\u041e\u0442\u0432\u0435\u0442\u0438\u0442\u044c:\n<code>/reply " + msg.getId() + " \u0432\u0430\u0448 \u043e\u0442\u0432\u0435\u0442</code>");
                adminMsg.setParseMode("HTML");
                bot.execute(adminMsg);
                sendMsg(chatId, "en".equals(lang) ?
                    "\u2705 Your message has been sent to support! We'll reply within 24 hours." :
                    "\u2705 \u0412\u0430\u0448\u0435 \u0441\u043e\u043e\u0431\u0449\u0435\u043d\u0438\u0435 \u043e\u0442\u043f\u0440\u0430\u0432\u043b\u0435\u043d\u043e \u0432 \u043f\u043e\u0434\u0434\u0435\u0440\u0436\u043a\u0443! \u041e\u0442\u0432\u0435\u0442\u0438\u043c \u0432 \u0442\u0435\u0447\u0435\u043d\u0438\u0435 24 \u0447\u0430\u0441\u043e\u0432.",
                    getMainMenuKeyboard(lang));
            } catch (Exception e) {
                sendMsg(chatId, "\u274c " + e.getMessage());
            }
            return true;
        }

        // ========== ПОДДЕРЖКА ==========
        if (text.equals("💬 Поддержка") || text.equals("💬 Support") || text.equals("/support")) {
            userStates.put(chatId, STATE_WAITING_SUPPORT);
            sendMsg(chatId, "en".equals(lang) ?
                "💬 <b>Support</b>\n\nJust type your message and send it.\nWe'll reply within 24 hours.\n\n⚠️ Max 1 message per minute." :
                "💬 <b>Поддержка</b>\n\nПросто напишите ваше сообщение и отправьте.\nМы ответим в течение 24 часов.\n\n⚠️ Не чаще 1 сообщения в минуту.");
            return true;
        }

        if (text.startsWith("/support ")) {
            String question = text.substring(9).trim();
            if (question.isEmpty()) {
                sendMsg(chatId, "en".equals(lang) ? "Enter your question:\n/support your question" : "Введите текст вопроса:\n/support ваш вопрос");
                return true;
            }
            if (!supportService.canSendMessage(chatId)) {
                sendMsg(chatId, "en".equals(lang) ? "⏳ Too many messages. Try again in a minute." : "⏳ Слишком часто. Попробуйте через минуту.");
                return true;
            }
            try {
                User sender = userService.getUser(chatId);
                String displayName = sender != null && sender.getFirstName() != null ? sender.getFirstName() : "@" + (sender != null && sender.getUsername() != null ? sender.getUsername() : String.valueOf(chatId));
                SupportMessage msg = supportService.createMessage(chatId, sender != null ? sender.getUsername() : null, question);

                SendMessage adminMsg = new SendMessage();
                adminMsg.setChatId(com.worldatlas.bot.service.UserService.MAIN_ADMIN_ID);
                adminMsg.setText("🆘 <b>Обращение в поддержку #" + msg.getId() + "</b>\n\n" +
                    "👤 " + com.worldatlas.bot.service.Html.escape(displayName) + " (<code>" + chatId + "</code>)\n" +
                    "💬 " + com.worldatlas.bot.service.Html.escape(question) + "\n\n" +
                    "Ответить:\n<code>/reply " + msg.getId() + " ваш ответ</code>\nили напрямую:\n<code>/reply " + chatId + " ваш ответ</code>");
                adminMsg.setParseMode("HTML");
                bot.execute(adminMsg);

                sendMsg(chatId, "en".equals(lang) ?
                    "✅ Your message has been sent to support! We'll reply within 24 hours." :
                    "✅ Ваше сообщение отправлено в поддержку! Ответим в течение 24 часов.",
                    getMainMenuKeyboard(lang));
            } catch (Exception e) {
                sendMsg(chatId, "❌ " + e.getMessage());
            }
            return true;
        }
        return false;
    }

}
