package com.worldatlas.bot.bot;

import org.telegram.telegrambots.meta.api.objects.webapp.WebAppInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import lombok.extern.slf4j.Slf4j;
import com.worldatlas.bot.entity.City;
import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.service.CityService;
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
import com.worldatlas.bot.service.RateLimitService;
import org.springframework.beans.factory.annotation.Value;

import static com.worldatlas.bot.bot.WorldAtlasBot.*;

/** Кнопки под сообщениями: админка, скачивание, донаты. */
class ButtonCommands extends BotModule {
    ButtonCommands(WorldAtlasBot bot) {
        super(bot);
    }

    /** Модератор и выше смотрят панель и банят; роли меняют только админ и владелец. */
    private boolean allowed(User actor, String data) {
        if (actor == null) return false;
        User.Role role = actor.getRole();
        boolean owner = role == User.Role.OWNER || actor.getChatId().equals(com.worldatlas.bot.service.UserService.MAIN_ADMIN_ID);
        boolean admin = owner || role == User.Role.ADMIN;
        boolean staff = admin || role == User.Role.MODERATOR;
        if (!staff) return false;
        if (data.startsWith("ticket_delete_")) return admin;
        if (!data.startsWith("user_")) return true;
        if (data.startsWith("user_cancel_")) return true;
        boolean roleChange = data.startsWith("user_promote_") || data.startsWith("user_demote_") || data.startsWith("user_set_role_");
        if (roleChange && !admin) return false;
        // чужую роль не ниже своей трогает только владелец
        java.util.regex.Matcher id = java.util.regex.Pattern.compile("\\d+").matcher(data);
        if (owner || !id.find()) return true;
        User target = userService.getUser(Long.parseLong(id.group()));
        return target == null || (target.getRole() != User.Role.OWNER && target.getRole() != User.Role.ADMIN);
    }

    void onButton(org.telegram.telegrambots.meta.api.objects.CallbackQuery callbackQuery) {
        String data = callbackQuery.getData();
        Long chatId = callbackQuery.getMessage().getChatId();
        String _dlLang = "ru";
        try { com.worldatlas.bot.entity.User _u = userService.getUser(chatId); if (_u != null && _u.getLanguage() != null) _dlLang = _u.getLanguage(); } catch (Exception ignored) {}
        if (data != null && data.startsWith("download_")) { answerCallback(callbackQuery.getId()); handleDownloadCallback(chatId, data, _dlLang); return; }
        Integer messageId = callbackQuery.getMessage().getMessageId();
        String callbackId = callbackQuery.getId();

        // Данные кнопки можно подделать своим клиентом, поэтому права проверяются на каждом нажатии
        if (data.startsWith("admin_") || data.startsWith("ticket_") || data.startsWith("users_page_") || data.startsWith("user_")) {
            User actor = userService.getUser(chatId);
            if (!allowed(actor, data)) {
                log.warn("Denied admin button {} for {}", data, chatId);
                answerCallback(callbackId);
                return;
            }
        }

        try {
            if (data.equals("admin_stats")) {
                answerCallback(callbackId);
                long totalUsers = userService.getAllUsers().size();
                long totalTickets = supportService.getAllTickets().size();
                long newTickets = supportService.getUnanswered().size();

                String body = "📊 <b>STATS</b>\n\n👥 Users: " + totalUsers + "\n📨 Tickets: " + totalTickets + "\n🆕 New: " + newTickets;
                editMessageText(chatId, messageId, body);
            }
            else if (data.equals("admin_close")) {
                answerCallback(callbackId);
                try {
                    org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage del =
                        new org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage();
                    del.setChatId(chatId);
                    del.setMessageId(messageId);
                    bot.execute(del);
                } catch (Exception ignored) {}
            }
            // ========== КНОПКА: Пользователи ==========
            else if (data.equals("admin_users")) {
                answerCallback(callbackId);
                User currentUser = userService.getUser(chatId);

                if (currentUser == null || (currentUser.getRole() != User.Role.OWNER && currentUser.getRole() != User.Role.ADMIN && currentUser.getRole() != User.Role.MODERATOR)) {
                    editMessageText(chatId, messageId, "❌ No permission.");
                    return;
                }

                List<User> users = userService.getAllUsers();
                int pageSize = 10;
                int totalPages = (users.size() + pageSize - 1) / pageSize;

                StringBuilder body = new StringBuilder();
                body.append("👥 <b>USERS (Page 1/" + totalPages + ")</b>\n\n");

                int end = Math.min(pageSize, users.size());
                int count = 0;
                for (int i = end - 1; i >= 0; i--, count++) {
                    User u = users.get(i);
                    String name = com.worldatlas.bot.service.Html.escape(u.getUsername() != null && !u.getUsername().isBlank() ? "@" + u.getUsername() : u.getFirstName() != null ? u.getFirstName() : "без имени")
                        + (com.worldatlas.bot.service.UserService.isApp(u.getChatId()) ? " (app)" : "");
                    String roleEmoji = switch (u.getRole()) {
                        case OWNER -> "💎";
                        case ADMIN -> "👑";
                        case MODERATOR -> "🛡️";
                        case SUPPORT -> "🎧";
                        case USER -> "👤";
                    };
                    body.append(count + 1).append(". ").append(roleEmoji).append(" ").append(name).append("\n");
                }

                // Кнопки навигации
                InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
                List<List<InlineKeyboardButton>> rows = new ArrayList<>();

                List<InlineKeyboardButton> navRow = new ArrayList<>();
                navRow.add(createInlineButton("📊 1/" + totalPages, "users_page_1"));
                if (totalPages > 1) {
                    navRow.add(createInlineButton("Next ➡️", "users_page_2"));
                }
                rows.add(navRow);

                List<InlineKeyboardButton> backRow = new ArrayList<>();
                backRow.add(createInlineButton("🔙 Back", "admin_stats"));
                rows.add(backRow);

                markup.setKeyboard(rows);

                EditMessageText edit = new EditMessageText();
                edit.setChatId(chatId);
                edit.setMessageId(messageId);
                edit.setText(body.toString());
                edit.setParseMode("HTML");
                edit.setReplyMarkup(markup);

                bot.execute(edit);
            }
            // ========== КНОПКА: Обращения ==========
            else if (data.equals("admin_tickets")) {
                answerCallback(callbackId);
                User currentUser = userService.getUser(chatId);

                if (currentUser == null || (currentUser.getRole() != User.Role.OWNER && currentUser.getRole() != User.Role.ADMIN && currentUser.getRole() != User.Role.MODERATOR)) {
                    editMessageText(chatId, messageId, "❌ No permission.");
                    return;
                }

                List<SupportMessage> tickets = supportService.getUnanswered();

                if (tickets.isEmpty()) {
                    editMessageText(chatId, messageId, "✅ No unanswered tickets!");
                    return;
                }

                StringBuilder body = new StringBuilder();
                body.append("📨 <b>UNANSWERED TICKETS</b>\n\n");

                int count = 0;
                for (SupportMessage ticket : tickets) {
                    if (count >= 10) break;
                    count++;
                    User from = userService.getUser(ticket.getChatId());
                    String sender = from == null ? "без имени"
                        : from.getUsername() != null && !from.getUsername().isBlank() ? "@" + from.getUsername()
                        : String.valueOf(from.getFirstName());
                    body.append(count).append(". From: ").append(com.worldatlas.bot.service.Html.escape(sender)).append("\n");
                    body.append("💬 ").append(ticket.getText() != null ? com.worldatlas.bot.service.Html.escape(ticket.getText().substring(0, Math.min(50, ticket.getText().length()))) : "N/A").append("...\n\n");
                }

                InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
                List<List<InlineKeyboardButton>> rows = new ArrayList<>();

                List<InlineKeyboardButton> backRow = new ArrayList<>();
                backRow.add(createInlineButton("🔙 Back", "admin_stats"));
                rows.add(backRow);

                markup.setKeyboard(rows);

                EditMessageText edit = new EditMessageText();
                edit.setChatId(chatId);
                edit.setMessageId(messageId);
                edit.setText(body.toString());
                edit.setParseMode("HTML");
                edit.setReplyMarkup(markup);

                bot.execute(edit);
            }
            // ========== КНОПКА: Создать пользовательский город ==========
            else if (data.equals("create_custom_city")) {
                answerCallback(callbackId);
                User currentUser = userService.getUser(chatId);
                String currentLang = currentUser != null ? currentUser.getLanguage() : "en";
                userStates.put(chatId, STATE_WAITING_CUSTOM_CITY_NAME);
                sendMsg(chatId, "en".equals(currentLang) ?
                    "🏙️ Enter the name of your custom city:" :
                    "🏙️ Введите название вашего пользовательского города:");
            }
            // ========== ПАГИНАЦИЯ ПОЛЬЗОВАТЕЛЕЙ ==========
            else if (data.startsWith("users_page_")) {
                answerCallback(callbackId);
                int page = Integer.parseInt(data.replace("users_page_", ""));

                List<User> users = userService.getAllUsers();
                int pageSize = 10;
                int totalPages = (users.size() + pageSize - 1) / pageSize;

                if (page < 1 || page > totalPages) {
                    editMessageText(chatId, messageId, "❌ Invalid page");
                    return;
                }

                int start = (page - 1) * pageSize;
                int end = Math.min(start + pageSize, users.size());

                StringBuilder body = new StringBuilder();
                body.append("👥 <b>USERS (Page " + page + "/" + totalPages + ")</b>\n\n");

                int count = 0;
                for (int i = end - 1; i >= start; i--, count++) {
                    User u = users.get(i);
                    String name = com.worldatlas.bot.service.Html.escape(u.getUsername() != null && !u.getUsername().isBlank() ? "@" + u.getUsername() : u.getFirstName() != null ? u.getFirstName() : "без имени")
                        + (com.worldatlas.bot.service.UserService.isApp(u.getChatId()) ? " (app)" : "");
                    String roleEmoji = switch (u.getRole()) {
                        case OWNER -> "💎";
                        case ADMIN -> "👑";
                        case MODERATOR -> "🛡️";
                        case SUPPORT -> "🎧";
                        case USER -> "👤";
                    };
                    body.append(count + 1).append(". ").append(roleEmoji).append(" ").append(name).append("\n");
                }

                // Кнопки навигации
                InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
                List<List<InlineKeyboardButton>> rows = new ArrayList<>();

                List<InlineKeyboardButton> navRow = new ArrayList<>();
                if (page > 1) {
                    navRow.add(createInlineButton("⬅️ Prev", "users_page_" + (page - 1)));
                }
                navRow.add(createInlineButton("📊 " + page + "/" + totalPages, "users_page_" + page));
                if (page < totalPages) {
                    navRow.add(createInlineButton("Next ➡️", "users_page_" + (page + 1)));
                }
                rows.add(navRow);

                List<InlineKeyboardButton> backRow = new ArrayList<>();
                backRow.add(createInlineButton("🔙 Back", "admin_stats"));
                rows.add(backRow);

                markup.setKeyboard(rows);

                EditMessageText edit = new EditMessageText();
                edit.setChatId(chatId);
                edit.setMessageId(messageId);
                edit.setText(body.toString());
                edit.setParseMode("HTML");
                edit.setReplyMarkup(markup);

                bot.execute(edit);
            }

                        else if (data.startsWith("ticket_status_")) {
                answerCallback(callbackId);
                String[] parts = data.split("_", 4);
                if (parts.length == 4) {
                    Long ticketId = Long.parseLong(parts[2]);
                    SupportMessage.TicketStatus status = SupportMessage.TicketStatus.valueOf(parts[3]);
                    supportService.updateStatus(ticketId, status);
                    editMessageText(chatId, messageId, "✅ Status updated to " + parts[3]);
                }
            }
            else if (data.startsWith("ticket_delete_")) {
                answerCallback(callbackId);
                Long ticketId = Long.parseLong(data.replace("ticket_delete_", ""));
                supportService.deleteById(ticketId);
                editMessageText(chatId, messageId, "✅ Deleted");
            }

            else if (data.startsWith("user_promote_")) {
                answerCallback(callbackId);
                String targetId = data.replace("user_promote_", "");
                User current = userService.getUser(chatId);

                if (current == null || (current.getRole() != User.Role.OWNER && current.getRole() != User.Role.ADMIN)) {
                    editMessageText(chatId, messageId, "❌ No permission.");
                    return;
                }

                InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
                List<List<InlineKeyboardButton>> kb = new ArrayList<>();

                List<InlineKeyboardButton> r1 = new ArrayList<>();
                r1.add(createInlineButton("🛡️ Moderator", "user_set_role_" + targetId + "_MODERATOR"));
                r1.add(createInlineButton("👑 Admin", "user_set_role_" + targetId + "_ADMIN"));
                kb.add(r1);

                if (current.getRole() == User.Role.OWNER) {
                    List<InlineKeyboardButton> r2 = new ArrayList<>();
                    r2.add(createInlineButton("💎 Owner", "user_set_role_" + targetId + "_OWNER"));
                    kb.add(r2);
                }

                List<InlineKeyboardButton> rc = new ArrayList<>();
                rc.add(createInlineButton("❌ Cancel", "user_cancel_" + targetId));
                kb.add(rc);

                markup.setKeyboard(kb);

                EditMessageText edit = new EditMessageText();
                edit.setChatId(chatId);
                edit.setMessageId(messageId);
                User chosen = userService.getUser(Long.parseLong(targetId));
                edit.setText("⬆️ Select role for " + (chosen != null && chosen.getUsername() != null
                    ? "@" + chosen.getUsername() : "this user") + ":");
                edit.setParseMode("HTML");
                edit.setReplyMarkup(markup);
                bot.execute(edit);
            }

            else if (data.startsWith("user_demote_")) {
                answerCallback(callbackId);
                Long targetId = Long.parseLong(data.replace("user_demote_", ""));
                User current = userService.getUser(chatId);
                User target = userService.getUser(targetId);

                if (current == null || target == null) {
                    editMessageText(chatId, messageId, "❌ Error.");
                    return;
                }

                if ((target.getRole() == User.Role.OWNER || target.getRole() == User.Role.ADMIN) && current.getRole() != User.Role.OWNER) {
                    editMessageText(chatId, messageId, "❌ Only owner can demote admins.");
                    return;
                }

                User.Role newRole = switch (target.getRole()) {
                    case OWNER -> User.Role.ADMIN;
                    case ADMIN -> User.Role.MODERATOR;
                    case MODERATOR -> User.Role.USER;
                    default -> User.Role.USER;
                };

                target.setRole(newRole);
                userService.saveUser(target);
                editMessageText(chatId, messageId, "✅ Demoted to " + newRole);
            }

            else if (data.startsWith("user_set_role_")) {
                answerCallback(callbackId);
                String[] parts = data.split("_");
                if (parts.length >= 5) {
                    Long targetId = Long.parseLong(parts[3]);
                    User.Role newRole = User.Role.valueOf(parts[4]);
                    User current = userService.getUser(chatId);
                    User target = userService.getUser(targetId);

                    if (current == null || target == null) {
                        editMessageText(chatId, messageId, "❌ Error.");
                        return;
                    }

                    if (newRole == User.Role.OWNER && current.getRole() != User.Role.OWNER) {
                        editMessageText(chatId, messageId, "❌ Only owner can promote to owner.");
                        return;
                    }

                    if (current.getRole() == User.Role.ADMIN && (newRole == User.Role.ADMIN || newRole == User.Role.OWNER)) {
                        editMessageText(chatId, messageId, "❌ Admins can only promote to moderator.");
                        return;
                    }

                    target.setRole(newRole);
                    userService.saveUser(target);
                    editMessageText(chatId, messageId, "✅ Promoted to " + newRole);
                }
            }

            else if (data.startsWith("user_ban_")) {
                answerCallback(callbackId);
                Long targetId = Long.parseLong(data.replace("user_ban_", ""));
                User current = userService.getUser(chatId);
                User target = userService.getUser(targetId);

                if (current == null || target == null) {
                    editMessageText(chatId, messageId, "❌ Error.");
                    return;
                }

                if ((target.getRole() == User.Role.OWNER || target.getRole() == User.Role.ADMIN) && current.getRole() != User.Role.OWNER) {
                    editMessageText(chatId, messageId, "❌ Only owner can ban admins.");
                    return;
                }

                target.setBanned(true);
                userService.saveUser(target);
                editMessageText(chatId, messageId, "🚫 User banned.");
            }

            else if (data.startsWith("user_unban_")) {
                answerCallback(callbackId);
                Long targetId = Long.parseLong(data.replace("user_unban_", ""));
                User target = userService.getUser(targetId);

                if (target != null) {
                    target.setBanned(false);
                    userService.saveUser(target);
                    editMessageText(chatId, messageId, "✅ User unbanned.");
                }
            }

            else if (data.startsWith("user_cancel_")) {
                answerCallback(callbackId);
                try {
                    org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage del =
                        new org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage();
                    del.setChatId(chatId);
                    del.setMessageId(messageId);
                    bot.execute(del);
                } catch (Exception ignored) {}
            }

        } catch (Exception e) {
            answerCallback(callbackId);
        }

        // === DONATE CALLBACKS: 25 and 50 stars ===
        if ("donate_25".equals(data)) {
            answerCallback(callbackId);
            try {
                org.telegram.telegrambots.meta.api.methods.send.SendInvoice invoice25 =
                    new org.telegram.telegrambots.meta.api.methods.send.SendInvoice();
                invoice25.setChatId(String.valueOf(chatId));
                invoice25.setTitle("Support WorldTimeMap (Small)");
                invoice25.setDescription("Every star counts! Thank you for supporting the project. ❤️");
                invoice25.setPayload("donate25_" + chatId);
                invoice25.setCurrency("XTR");
                invoice25.setPrices(java.util.List.of(
                    new org.telegram.telegrambots.meta.api.objects.payments.LabeledPrice("Support", 25)
                ));
                bot.execute(invoice25);
            } catch (Exception e) {
                sendMsg(chatId, "❌ Failed to create invoice: " + e.getMessage());
            }
            return;
        }

        if ("donate_50".equals(data)) {
            answerCallback(callbackId);
            try {
                org.telegram.telegrambots.meta.api.methods.send.SendInvoice invoice50 =
                    new org.telegram.telegrambots.meta.api.methods.send.SendInvoice();
                invoice50.setChatId(String.valueOf(chatId));
                invoice50.setTitle("Support WorldTimeMap");
                invoice50.setDescription("Help keep WorldTimeMap servers running. Thank you! ❤️");
                invoice50.setPayload("donate50_" + chatId);
                invoice50.setCurrency("XTR");
                invoice50.setPrices(java.util.List.of(
                    new org.telegram.telegrambots.meta.api.objects.payments.LabeledPrice("Support", 50)
                ));
                bot.execute(invoice50);
            } catch (Exception e) {
                sendMsg(chatId, "❌ Failed to create invoice: " + e.getMessage());
            }
            return;
        }

    }
}
