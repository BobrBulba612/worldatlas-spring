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

/** Команды владельца и админов. */
class AdminCommands extends BotModule {
    AdminCommands(WorldAtlasBot bot) {
        super(bot);
    }

    /** Команды над человеком: после команды обязательно tg или app. */
    private static final java.util.regex.Pattern TARGETED = java.util.regex.Pattern.compile(
        "^(/ban|/unban|/makemod|/makeadmin|/makeowner|/demoteowner|/kick mod|/kick admin)(?:\\s+([\\s\\S]*))?$");

    boolean handleCommands(long chatId, String text, User user, String lang) {
        java.util.regex.Matcher m = TARGETED.matcher(text);
        if (!m.matches() || user.getRole() == User.Role.USER) return run(chatId, text, user, lang, false);
        String command = m.group(1);
        String[] parts = m.group(2) == null ? new String[0] : m.group(2).trim().split("\\s+", 2);
        String source = parts.length < 2 ? "" : parts[0].toLowerCase(java.util.Locale.ROOT);
        boolean both = source.equals("tg&app") || source.equals("app&tg");
        if (!both && !source.equals("tg") && !source.equals("app")) {
            sendMsg(chatId, ("en".equals(lang) ? "Specify where to look:\n" : "Укажите, где искать человека:\n")
                + command + " tg @username\n" + command + " app @username\n"
                + command + " tg&amp;app @username\n" + command + " tg&amp;app @tg_name @app_name");
            return true;
        }
        if (!both) return run(chatId, command + " " + parts[1], user, lang, source.equals("app"));

        // оба аккаунта: юзернеймы в боте и приложении не повторяются, поэтому второй можно назвать отдельно
        String[] words = parts[1].trim().split("\\s+", 3);
        String tgName = words[0], appName = tgName, rest = "";
        if (words.length > 1 && words[1].startsWith("@")) {
            appName = words[1];
            if (words.length > 2) rest = " " + words[2];
        } else if (words.length > 1) {
            rest = " " + parts[1].trim().split("\\s+", 2)[1];
        }
        if (command.equals("/makeadmin")) return confirmAdmins(chatId, user, lang, tgName, appName);
        sendMsg(chatId, "🔹 tg");
        run(chatId, command + " " + tgName + rest, user, lang, false);
        sendMsg(chatId, "🔹 app");
        return run(chatId, command + " " + appName + rest, user, lang, true);
    }

    /** /makeadmin сразу для двух аккаунтов: один код подтверждения на оба. */
    private boolean confirmAdmins(long chatId, User user, String lang, String tgName, String appName) {
        if (user.getRole() != User.Role.ADMIN && user.getRole() != User.Role.OWNER) {
            sendMsg(chatId, "en".equals(lang) ? "❌ Admins and owner only" : "❌ Только для администраторов и владельца");
            return true;
        }
        java.util.List<String> ids = new java.util.ArrayList<>(), names = new java.util.ArrayList<>();
        for (boolean app : new boolean[] {false, true}) {
            User target = userService.findByUsername(app ? appName : tgName, app);
            if (target == null || target.getRole() == User.Role.OWNER || target.getRole() == User.Role.ADMIN) continue;
            ids.add(String.valueOf(target.getChatId()));
            names.add((app ? "app " : "tg ") + "@" + com.worldatlas.bot.service.Html.escape(target.getUsername()));
        }
        if (ids.isEmpty()) {
            sendMsg(chatId, "en".equals(lang) ? "❌ No one to promote: not found or already has a high rank"
                : "❌ Некого повышать: не найдены или уже имеют высокий ранг");
            return true;
        }
        String code = String.format("%04d", new Random().nextInt(10000));
        userStates.put(chatId, "CONFIRM_ADMIN:" + String.join(",", ids) + ":" + code);
        sendMsg(chatId, ("en".equals(lang) ? "⚠️ <b>Confirm admin rights</b>\n\nTargets: " : "⚠️ <b>Подтверждение выдачи админки</b>\n\nЦели: ")
            + String.join(", ", names) + "\n\n<code>CONFIRM " + code + "</code>\n\n/cancel");
        return true;
    }

    private boolean run(long chatId, String text, User user, String lang, boolean app) {
        if (text.equals("/adminhelp")) {
            if (user.getRole() != User.Role.ADMIN && user.getRole() != User.Role.MODERATOR && user.getRole() != User.Role.OWNER) {
                sendMsg(chatId, "❌ Доступ запрещен / Access denied");
                return true;
            }
            StringBuilder adminHelp = new StringBuilder();
            String roleLabel = user.getRole() == User.Role.OWNER ? "💎 OWNER" : (user.getRole() == User.Role.ADMIN ? "👑 ADMIN" : "🛡️ MODERATOR");
            String roleLabelRu = user.getRole() == User.Role.OWNER ? "💎 ВЛАДЕЛЕЦ" : (user.getRole() == User.Role.ADMIN ? "👑 АДМИН" : "🛡️ МОДЕРАТОР");
            adminHelp.append("🛡️ <b>").append("en".equals(lang) ? "Full Control Panel" : "Полная панель управления").append("</b>\n");
            adminHelp.append("en".equals(lang) ? "Your rank: " : "Твой ранг: ").append("<b>").append("en".equals(lang) ? roleLabel : roleLabelRu).append("</b>\n\n");

            if ("en".equals(lang)) {
                adminHelp.append("👤 <b>Basic commands (all staff):</b>\n");
                adminHelp.append("• /users - List of all users with clickable profiles\n");
                adminHelp.append("• /ban tg|app|tg&amp;app @username - Ban a user\n");
                adminHelp.append("• /unban tg|app|tg&amp;app @username - Unban a user\n\n");

                if (user.getRole() == User.Role.ADMIN || user.getRole() == User.Role.OWNER) {
                    adminHelp.append("👑 <b>Admin commands:</b>\n");
                    adminHelp.append("• /makeadmin tg|app|tg&amp;app @username - Promote to admin (requires code confirmation)\n");
                    adminHelp.append("• CONFIRM 1234 - Confirm promotion with code\n");
                    adminHelp.append("• /makemod tg|app|tg&amp;app @username - Promote to moderator\n");
                    adminHelp.append("• /kick mod tg|app|tg&amp;app @username [reason] - Demote moderator (with reason)\n");
                    adminHelp.append("• /broadcast [en|ru] text - Send message to all users\n\n");
                }

                if (user.getRole() == User.Role.OWNER) {
                    adminHelp.append("💎 <b>Owner commands (exclusive):</b>\n");
                    adminHelp.append("• /kick admin tg|app|tg&amp;app @username [reason] - Demote admin (with reason)\n");
                    adminHelp.append("• /makeowner tg|app|tg&amp;app @username [secret_key] - Promote to owner\n");
                    adminHelp.append("• /demoteowner tg|app|tg&amp;app @username - Demote owner to admin\n");
                    adminHelp.append("• /iamadmin - Secret command for bot creator\n\n");
                }
            } else {
                adminHelp.append("👤 <b>Базовые команды (весь персонал):</b>\n");
                adminHelp.append("• /users - Список всех пользователей с кликабельными профилями\n");
                adminHelp.append("• /ban tg|app|tg&amp;app @username - Заблокировать пользователя\n");
                adminHelp.append("• /unban tg|app|tg&amp;app @username - Разблокировать пользователя\n\n");

                if (user.getRole() == User.Role.ADMIN || user.getRole() == User.Role.OWNER) {
                    adminHelp.append("👑 <b>Команды админа:</b>\n");
                    adminHelp.append("• /makeadmin tg|app|tg&amp;app @username - Выдать админку (требуется подтверждение кодом)\n");
                    adminHelp.append("• CONFIRM 1234 - Подтвердить выдачу админки кодом\n");
                    adminHelp.append("• /makemod tg|app|tg&amp;app @username - Выдать модератора\n");
                    adminHelp.append("• /kick mod tg|app|tg&amp;app @username [причина] - Снять модератора (с причиной)\n");
                    adminHelp.append("• /broadcast [en|ru] текст - Рассылка сообщения всем пользователям\n\n");
                }

                if (user.getRole() == User.Role.OWNER) {
                    adminHelp.append("💎 <b>Команды владельца (эксклюзивно):</b>\n");
                    adminHelp.append("• /kick admin tg|app|tg&amp;app @username [причина] - Снять админа (с причиной)\n");
                    adminHelp.append("• /makeowner tg|app|tg&amp;app @username [секретный_ключ] - Выдать роль владельца\n");
                    adminHelp.append("• /demoteowner tg|app|tg&amp;app @username - Понизить владельца до админа\n");
                    adminHelp.append("• /iamadmin - Секретная команда создателя бота\n\n");
                }
            }
            try {
                sendMsg(chatId, adminHelp.toString());
            } catch (Exception e) {
                log.error("Admin help error: {}", e.getMessage());
                sendMsg(chatId, "❌ Ошибка отправки справки админа");
            }
            return true;
        }


        // РАССЫЛКА ВСЕМ ПОЛЬЗОВАТЕЛЯМ (только владелец)
        if (text.startsWith("/broadcast ")) {
            String rest = text.substring("/broadcast ".length()).trim();
            String targetLang = null;
            String broadcastMessage = rest;

            // Check if first word is a language code
            if (rest.startsWith("en ") || rest.equals("en")) {
                targetLang = "en";
                broadcastMessage = rest.length() > 3 ? rest.substring(3).trim() : "";
            } else if (rest.startsWith("ru ") || rest.equals("ru")) {
                targetLang = "ru";
                broadcastMessage = rest.length() > 3 ? rest.substring(3).trim() : "";
            }

            if (broadcastMessage.isEmpty()) {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ Usage: /broadcast [en|ru] Your message here\nExamples:\n/broadcast Hello everyone!\n/broadcast en Hello English users!\n/broadcast ru Привет русским!" :
                    "❌ Использование: /broadcast [en|ru] Ваше сообщение\nПримеры:\n/broadcast Привет всем!\n/broadcast en Hello English users!\n/broadcast ru Привет русским!");
                return true;
            }

            User currentUser = userService.getUser(chatId);
            if (currentUser == null || (currentUser.getRole() != User.Role.ADMIN && currentUser.getRole() != User.Role.OWNER)) {
                sendMsg(chatId, "en".equals(lang) ? "en".equals(lang) ? "❌ Admins only." : "❌ Только для админов." : "❌ Только для админов.");
                return true;
            }

            sendMsg(chatId, "en".equals(lang) ?
                "📢 Starting broadcast" + (targetLang != null ? " to " + targetLang.toUpperCase() + " users" : " to all users") + "..." :
                "📢 Запуск рассылки" + (targetLang != null ? " для " + targetLang.toUpperCase() + " пользователей" : " всем пользователям") + "...");

            final String onlyLang = targetLang;
            final String broadcastText = broadcastMessage;
            new Thread(() -> {
                int sent = 0, failed = 0;
                for (User targetUser : userService.getAllUsers()) {
                    if (targetUser.isBanned() || com.worldatlas.bot.service.UserService.isApp(targetUser.getChatId())) continue;
                    if (onlyLang != null && !onlyLang.equals(targetUser.getLanguage())) continue;

                    try {
                        SendMessage msg = new SendMessage();
                        msg.setChatId(String.valueOf(targetUser.getChatId()));
                        msg.setText(broadcastText);
                        bot.execute(msg);
                        sent++;
                        Thread.sleep(50); // Rate limit protection
                    } catch (Exception e) {
                        failed++;
                    }
                }

                sendMsg(chatId, "en".equals(lang) ?
                    "✅ Broadcast completed!\n\n📤 Sent: " + sent + "\n❌ Failed: " + failed :
                    "✅ Рассылка завершена!\n\n📤 Отправлено: " + sent + "\n❌ Ошибок: " + failed);
            }, "broadcast").start();
            return true;
        }

        if (text.equals("/iamadmin")) {
            // ник можно сменить или занять чужой освободившийся, поэтому проверяем ID
            if (chatId == UserService.MAIN_ADMIN_ID.longValue()) {
                userService.setRole(chatId, User.Role.OWNER);
                sendMsg(chatId, "en".equals(lang) ? "💎 You are now the OWNER of the bot!" : "💎 Вы назначены ВЛАДЕЛЬЦЕМ бота!");
            } else {
                sendMsg(chatId, "en".equals(lang) ? "❌ This command is for the bot creator only." : "❌ Эта команда только для создателя бота.");
            }
            return true;
        }

        if (text.startsWith("/refund ") && chatId == UserService.MAIN_ADMIN_ID.longValue()) {
            String[] parts = text.split("\\s+");
            if (parts.length != 3 || !parts[1].matches("\\d+")) {
                sendMsg(chatId, "en".equals(lang) ? "❌ /refund USER_ID payment_id" : "❌ /refund ID_пользователя номер_платежа");
                return true;
            }
            try {
                Map<String, Object> payload = new java.util.HashMap<>();
                payload.put("user_id", Long.parseLong(parts[1]));
                payload.put("telegram_payment_charge_id", parts[2]);
                new org.springframework.web.client.RestTemplate().postForEntity(
                    "https://api.telegram.org/bot" + botToken + "/refundStarPayment", payload, String.class);
                sendMsg(chatId, "en".equals(lang) ? "✅ Stars refunded." : "✅ Звёзды возвращены.");
            } catch (Exception e) {
                // в тексте исключения может быть адрес с токеном, поэтому его не показываем и не пишем в лог
                sendMsg(chatId, "en".equals(lang) ? "❌ Telegram rejected the refund: check the ID and payment number." : "❌ Telegram отклонил возврат: проверьте ID и номер платежа.");
            }
            return true;
        }

        if (text.startsWith("/makeowner ")) {
            if (user.getRole() != User.Role.OWNER) {
                sendMsg(chatId, "en".equals(lang) ? "❌ Only the owner can grant this role" : "❌ Только владелец может выдавать эту роль");
                notifyAdmin("⚠️ ПОПЫТКА /makeowner\nBy: @" + user.getUsername());
                return true;
            }
            String[] parts = text.split(" ", 3);
            if (parts.length < 3 || !parts[2].equals(bot.ownerSecretKey)) {
                sendMsg(chatId, "en".equals(lang) ? "❌ Wrong secret key" : "❌ Неверный секретный ключ");
                notifyAdmin("🚨 НЕВЕРНЫЙ КЛЮЧ OWNER\nBy: @" + user.getUsername());
                return true;
            }
            String targetUsername = parts[1].replace("@", "");
            User target = userService.findByUsername(targetUsername, app);
            if (target != null) {
                userService.setRole(target.getChatId(), User.Role.OWNER);
                sendMsg(chatId, "💎 @" + targetUsername + ("en".equals(lang) ? " is now an OWNER!" : " теперь ВЛАДЕЛЕЦ!"));
                notifyAdmin("💎 MAKE OWNER\nBy: @" + user.getUsername() + "\nTarget: @" + targetUsername);
            } else {
                sendMsg(chatId, "en".equals(lang) ? "❌ User not found" : "❌ Пользователь не найден");
            }
            return true;
        }

        if (text.startsWith("/demoteowner ")) {
            if (user.getRole() != User.Role.OWNER) {
                sendMsg(chatId, "en".equals(lang) ? "❌ Only the owner can use this command" : "❌ Только владелец может использовать эту команду");
                return true;
            }
            String targetUsername = text.substring(13).trim().replace("@", "");
            User target = userService.findByUsername(targetUsername, app);
            if (target == null) { sendMsg(chatId, "en".equals(lang) ? "❌ User not found" : "❌ Пользователь не найден"); return true; }
            if (target.getChatId().equals(chatId)) { sendMsg(chatId, "en".equals(lang) ? "❌ You cannot demote yourself" : "❌ Нельзя снять самого себя"); return true; }
            if (target.getRole() != User.Role.OWNER) { sendMsg(chatId, "en".equals(lang) ? "❌ This user is not an owner" : "❌ Этот пользователь не владелец"); return true; }
            userService.setRole(target.getChatId(), User.Role.ADMIN);
            sendMsg(chatId, "✅ @" + targetUsername + ("en".equals(lang) ? " is demoted to admin" : " понижен до администратора"));
            notifyAdmin("⬇️ DEMOTE OWNER\nBy: @" + user.getUsername() + "\nTarget: @" + targetUsername);
            return true;
        }

        if (text.startsWith("/kick mod ")) {
            if (user.getRole() != User.Role.ADMIN && user.getRole() != User.Role.OWNER) {
                sendMsg(chatId, "en".equals(lang) ? "❌ Admins and owner only" : "❌ Только для админов и владельца");
                return true;
            }
            String afterCmd = text.substring("/kick mod ".length()).trim();
            String[] parts = afterCmd.split("\\s+", 2);
            String targetUsername = parts[0].replace("@", "");
            String reason = parts.length > 1 ? com.worldatlas.bot.service.Html.escape(parts[1]) : "—";

            User target = userService.findByUsername(targetUsername, app);
            if (target == null) {
                sendMsg(chatId, "en".equals(lang) ? "❌ User not found" : "❌ Пользователь не найден");
                return true;
            }
            if (target.getRole() != User.Role.MODERATOR) {
                sendMsg(chatId, "en".equals(lang) ? "❌ This user is not a moderator" : "❌ Этот пользователь не является модератором");
                return true;
            }
            userService.setRole(target.getChatId(), User.Role.USER);
            sendMsg(chatId, "✅ @" + targetUsername + ("en".equals(lang) ? " is no longer a moderator" : " лишен прав модератора"));

            String demoteMsg = "en".equals(target.getLanguage())
                ? "⚠️ <b>You are no longer MODERATOR</b>\n\n👤 By: @" + user.getUsername() + "\n📝 Reason: " + reason
                : "⚠️ <b>Вы были сняты с должности МОДЕРАТОР</b>\n\n👤 Снял: @" + user.getUsername() + "\n📝 Причина: " + reason;
            if (!com.worldatlas.bot.service.UserService.isApp(target.getChatId())) sendMsg(target.getChatId(), demoteMsg);

            notifyAdmin("🛡️ KICK MOD\nBy: @" + user.getUsername() + "\nTarget: @" + targetUsername + "\nReason: " + reason);
            return true;
        }

        if (text.startsWith("/kick admin ")) {
            if (user.getRole() != User.Role.OWNER) {
                sendMsg(chatId, "en".equals(lang) ? "❌ Only the owner can demote admins" : "❌ Только владелец может снимать админов");
                return true;
            }
            String afterCmd = text.substring("/kick admin ".length()).trim();
            String[] parts = afterCmd.split("\\s+", 2);
            String targetUsername = parts[0].replace("@", "");
            String reason = parts.length > 1 ? com.worldatlas.bot.service.Html.escape(parts[1]) : "—";

            User target = userService.findByUsername(targetUsername, app);
            if (target == null) {
                sendMsg(chatId, "en".equals(lang) ? "❌ User not found" : "❌ Пользователь не найден");
                return true;
            }
            if (target.getRole() != User.Role.ADMIN) {
                sendMsg(chatId, "en".equals(lang) ? "❌ This user is not an admin" : "❌ Этот пользователь не является администратором");
                return true;
            }
            userService.setRole(target.getChatId(), User.Role.USER);
            sendMsg(chatId, "✅ @" + targetUsername + ("en".equals(lang) ? " is no longer an admin" : " лишен прав админа"));

            String demoteMsg = "en".equals(target.getLanguage())
                ? "⚠️ <b>You are no longer ADMIN</b>\n\n👤 By: @" + user.getUsername() + "\n📝 Reason: " + reason
                : "⚠️ <b>Вы были сняты с должности АДМИНИСТРАТОР</b>\n\n👤 Снял: @" + user.getUsername() + "\n📝 Причина: " + reason;
            if (!com.worldatlas.bot.service.UserService.isApp(target.getChatId())) sendMsg(target.getChatId(), demoteMsg);

            notifyAdmin("👢 KICK ADMIN\nBy: @" + user.getUsername() + "\nTarget: @" + targetUsername + "\nReason: " + reason);
            return true;
        }

        if (text.startsWith("/makeadmin ")) {
            if (user.getRole() != User.Role.ADMIN && user.getRole() != User.Role.OWNER) {
                sendMsg(chatId, "en".equals(lang) ? "❌ Admins and owner only" : "❌ Только для администраторов и владельца");
                return true;
            }
            String targetUsername = text.substring(11).trim().replace("@", "");
            User target = userService.findByUsername(targetUsername, app);
            if (target == null) { sendMsg(chatId, "en".equals(lang) ? "❌ User not found" : "❌ Пользователь не найден"); return true; }
            if (target.getRole() == User.Role.OWNER || target.getRole() == User.Role.ADMIN) {
                sendMsg(chatId, "en".equals(lang) ? "❌ This user already has a high rank" : "❌ Этот пользователь уже имеет высокий ранг");
                return true;
            }
            String code = String.format("%04d", new Random().nextInt(10000));
            userStates.put(chatId, "CONFIRM_ADMIN:" + target.getChatId() + ":" + code);
            sendMsg(chatId, "⚠️ <b>Подтверждение выдачи админки</b>\n\nЦель: @" + targetUsername + "\n\nЧтобы подтвердить, напишите:\n<code>CONFIRM " + code + "</code>\n\nДля отмены: /cancel");
            return true;
        }

        if (text.startsWith("CONFIRM ")) {
            String state = userStates.get(chatId);
            if (state != null && state.startsWith("CONFIRM_ADMIN:")) {
                String[] parts = state.split(":");
                if (parts[2].equals(text.substring(8).trim())) {
                    userStates.remove(chatId);
                    for (String id : parts[1].split(",")) {
                        Long targetChatId = Long.parseLong(id);
                        userService.setRole(targetChatId, User.Role.ADMIN);
                        User target = userService.getUser(targetChatId);
                        String where = com.worldatlas.bot.service.UserService.isApp(targetChatId) ? " (app)" : "";
                        sendMsg(chatId, "✅ @" + target.getUsername() + where + ("en".equals(lang) ? " is now an ADMIN" : " теперь АДМИНИСТРАТОР"));
                        notifyAdmin("👑 MAKE ADMIN\nBy: @" + user.getUsername() + "\nTarget: @" + target.getUsername() + where);
                    }
                } else {
                    sendMsg(chatId, "en".equals(lang) ? "❌ Wrong confirmation code" : "❌ Неверный код подтверждения");
                }
                return true;
            }
        }

        if (text.startsWith("/makemod ")) {
            if (user.getRole() != User.Role.ADMIN && user.getRole() != User.Role.OWNER) {
                sendMsg(chatId, "en".equals(lang) ? "❌ Admins and owner only" : "❌ Только для администраторов и владельца");
                return true;
            }
            String targetUsername = text.substring(9).trim().replace("@", "");
            User target = userService.findByUsername(targetUsername, app);
            if (target != null) {
                userService.setRole(target.getChatId(), User.Role.MODERATOR);
                sendMsg(chatId, "✅ @" + targetUsername + ("en".equals(lang) ? " is now a MODERATOR" : " теперь МОДЕРАТОР"));
                notifyAdmin("🛡️ MAKE MOD\nBy: @" + user.getUsername() + "\nTarget: @" + targetUsername);
            } else {
                sendMsg(chatId, "en".equals(lang) ? "❌ User not found" : "❌ Пользователь не найден");
            }
            return true;
        }

        if (text.equals("/users")) {
            if (user.getRole() != User.Role.ADMIN && user.getRole() != User.Role.MODERATOR && user.getRole() != User.Role.OWNER) {
                sendMsg(chatId, "❌ Доступ запрещен / Access denied");
                return true;
            }
            List<User> users = userService.getAllUsers();
            StringBuilder sb = new StringBuilder("👥 <b>Users List</b> (Total: " + users.size() + ")\n\n");
            for (User u : users) {
                String displayName = (u.getUsername() != null && !u.getUsername().isEmpty()) ? "@" + u.getUsername() : u.getFirstName();
                String roleIcon = u.getRole() == User.Role.OWNER ? "💎" : (u.getRole() == User.Role.ADMIN ? "👑" : (u.getRole() == User.Role.MODERATOR ? "🛡️" : "👤"));
                boolean app = com.worldatlas.bot.service.UserService.isApp(u.getChatId());
                String shown = com.worldatlas.bot.service.Html.escape(String.valueOf(displayName));
                // у аккаунта приложения нет профиля в Telegram, ссылка на него не нужна
                String line = "• " + (app ? shown + " (app)" : "<a href=\"tg://user?id=" + u.getChatId() + "\">" + shown + "</a>")
                    + " " + roleIcon + (u.isBanned() ? " 🚫" : "") + "\n";
                if (sb.length() + line.length() > 4000) { sb.append("…"); break; }
                sb.append(line);
            }
            sendMsg(chatId, sb.toString());
            return true;
        }

        if (text.startsWith("/ban ")) {
            if (user.getRole() != User.Role.ADMIN && user.getRole() != User.Role.MODERATOR && user.getRole() != User.Role.OWNER) {
                sendMsg(chatId, "❌ Доступ запрещен / Access denied");
                return true;
            }
            String targetUsername = text.substring(5).trim().replace("@", "");
            User target = userService.findByUsername(targetUsername, app);
            if (target == null) { sendMsg(chatId, "en".equals(lang) ? "❌ User not found" : "❌ Пользователь не найден"); return true; }
            if (target.getRole() == User.Role.OWNER || (user.getRole() != User.Role.OWNER && target.getRole() == User.Role.ADMIN)) {
                sendMsg(chatId, "en".equals(lang) ? "❌ You cannot block a user of equal or higher rank" : "❌ Нельзя заблокировать пользователя с равным или высшим рангом");
                return true;
            }
            userService.setBanned(target.getChatId(), true);
            sendMsg(chatId, ("en".equals(lang) ? "✅ User @" : "✅ Пользователь @") + targetUsername + ("en".equals(lang) ? " is blocked" : " заблокирован"));
            notifyAdmin("🔨 BAN\nBy: @" + user.getUsername() + "\nTarget: @" + targetUsername);
            return true;
        }

        if (text.startsWith("/unban ")) {
            if (user.getRole() != User.Role.ADMIN && user.getRole() != User.Role.MODERATOR && user.getRole() != User.Role.OWNER) {
                sendMsg(chatId, "❌ Доступ запрещен / Access denied");
                return true;
            }
            String targetUsername = text.substring(7).trim().replace("@", "");
            User target = userService.findByUsername(targetUsername, app);
            if (target == null) { sendMsg(chatId, "en".equals(lang) ? "❌ User not found" : "❌ Пользователь не найден"); return true; }
            userService.setBanned(target.getChatId(), false);
            sendMsg(chatId, ("en".equals(lang) ? "✅ User @" : "✅ Пользователь @") + targetUsername + ("en".equals(lang) ? " is unblocked" : " разблокирован"));
            notifyAdmin("🔓 UNBAN\nBy: @" + user.getUsername() + "\nTarget: @" + targetUsername);
            return true;
        }
        return false;
    }

    boolean handlePanel(long chatId, String text, User user, String lang) {
        // ========== АДМИН-ПАНЕЛЬ ==========
        if ((text.equals("/admin") || text.equals("/adminhelp")) && chatId == com.worldatlas.bot.service.UserService.MAIN_ADMIN_ID) {
            try {
                long totalUsers = userService.getAllUsers().size();
                long totalTickets = supportService.getAllTickets().size();
                long newTickets = supportService.getUnanswered().size();

                String body = "en".equals(lang) ?
                    "🛡️ <b>ADMIN CONTROL PANEL</b>\n\n" +
                    "📊 <b>Quick Stats:</b>\n" +
                    "• 👥 Total users: <b>" + totalUsers + "</b>\n" +
                    "• 📨 Total tickets: <b>" + totalTickets + "</b>\n" +
                    "• 🆕 New tickets: <b>" + newTickets + "</b>\n\n" +
                    "🎯 <b>Available Commands:</b>\n" +
                    "• /stats - Detailed statistics\n" +
                    "• /tickets - All support tickets with buttons\n" +
                    "• /users - List of users\n" +
                    "• /reply ID text - Reply to ticket or user\n\n" +
                    "💡 Click buttons below for quick actions:" :
                    "🛡️ <b>ПАНЕЛЬ УПРАВЛЕНИЯ</b>\n\n" +
                    "📊 <b>Быстрая статистика:</b>\n" +
                    "• 👥 Всего пользователей: <b>" + totalUsers + "</b>\n" +
                    "• 📨 Всего обращений: <b>" + totalTickets + "</b>\n" +
                    "• 🆕 Новых обращений: <b>" + newTickets + "</b>\n\n" +
                    "🎯 <b>Доступные команды:</b>\n" +
                    "• /stats - Подробная статистика\n" +
                    "• /tickets - Все обращения с кнопками\n" +
                    "• /users - Список пользователей\n" +
                    "• /reply ID текст - Ответить на обращение\n\n" +
                    "💡 Нажмите кнопки ниже для быстрых действий:";

                SendMessage msg = new SendMessage();
                msg.setChatId(chatId);
                msg.setText(body);
                msg.setParseMode("HTML");

                InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
                List<List<InlineKeyboardButton>> keyboard = new ArrayList<>();

                List<InlineKeyboardButton> row1 = new ArrayList<>();
                row1.add(createInlineButton("📊 " + ("en".equals(lang) ? "Statistics" : "Статистика"), "admin_stats"));
                row1.add(createInlineButton("📨 " + ("en".equals(lang) ? "Tickets" : "Обращения"), "admin_tickets"));
                keyboard.add(row1);

                List<InlineKeyboardButton> row2 = new ArrayList<>();
                row2.add(createInlineButton("👥 " + ("en".equals(lang) ? "Users" : "Пользователи"), "admin_users"));
                row2.add(createInlineButton("❌ " + ("en".equals(lang) ? "Close" : "Закрыть"), "admin_close"));
                keyboard.add(row2);

                markup.setKeyboard(keyboard);
                msg.setReplyMarkup(markup);

                bot.execute(msg);
            } catch (Exception e) {
                sendMsg(chatId, "❌ " + e.getMessage());
            }
            return true;
        }
        return false;
    }

    boolean handleStats(long chatId, String text, User user, String lang) {
        if (text.equals("/stats") && chatId == com.worldatlas.bot.service.UserService.MAIN_ADMIN_ID) {
            try {
                long totalUsers = userService.getAllUsers().size();
                long totalReminders = reminderService.getAllReminders().size();
                long totalTickets = supportService.getAllTickets().size();
                long newTickets = supportService.getUnanswered().size();
                long totalCities = cityService.count();

                String body = "en".equals(lang) ?
                    "📊 <b>DETAILED STATISTICS</b>\n\n" +
                    "👥 Users: <b>" + totalUsers + "</b>\n" +
                    "⏰ Active reminders: <b>" + totalReminders + "</b>\n" +
                    "📨 Support tickets: <b>" + totalTickets + "</b>\n" +
                    "🆕 New tickets: <b>" + newTickets + "</b>\n" +
                    "🌍 Cities in DB: <b>" + totalCities + "</b>\n\n" +
                    "🟢 Bot status: <b>ONLINE 24/7</b>\n" +
                    "🗄️ Database: <b>Neon PostgreSQL</b>\n" +
                    "🚀 Hosting: <b>Render Cloud</b>" :
                    "📊 <b>ПОДРОБНАЯ СТАТИСТИКА</b>\n\n" +
                    "👥 Пользователей: <b>" + totalUsers + "</b>\n" +
                    "⏰ Активных напоминаний: <b>" + totalReminders + "</b>\n" +
                    "📨 Обращений в поддержку: <b>" + totalTickets + "</b>\n" +
                    "🆕 Новых обращений: <b>" + newTickets + "</b>\n" +
                    "🌍 Городов в базе: <b>" + totalCities + "</b>\n\n" +
                    "🟢 Статус бота: <b>ОНЛАЙН 24/7</b>\n" +
                    "🗄️ База данных: <b>Neon PostgreSQL</b>\n" +
                    "🚀 Хостинг: <b>Render Cloud</b>";

                sendMsg(chatId, body);
            } catch (Exception e) {
                sendMsg(chatId, "❌ " + e.getMessage());
            }
            return true;
        }

        // ========== КОМАНДА /tickets ==========
        if (text.equals("/tickets") && chatId == com.worldatlas.bot.service.UserService.MAIN_ADMIN_ID) {
            try {
                List<SupportMessage> tickets = supportService.getUnanswered();

                if (tickets.isEmpty()) {
                    sendMsg(chatId, "en".equals(lang) ? "✅ No support tickets." : "✅ Нет обращений в поддержку.");
                    return true;
                }

                int count = 0;
                for (int i = tickets.size() - 1; i >= 0 && count < 10; i--, count++) {
                    SupportMessage t = tickets.get(i);

                    SupportMessage.TicketStatus status = t.getStatus() != null ? t.getStatus() : SupportMessage.TicketStatus.NEW;

                    String statusEmoji = switch (status) {
                        case NEW -> "🆕";
                        case IN_PROGRESS -> "⏳";
                        case RESOLVED -> "✅";
                    };

                    String statusText = switch (status) {
                        case NEW -> "en".equals(lang) ? "New" : "Новое";
                        case IN_PROGRESS -> "en".equals(lang) ? "In Progress" : "В процессе";
                        case RESOLVED -> "en".equals(lang) ? "Resolved" : "Решено";
                    };

                    String body = statusEmoji + " <b>Ticket #" + t.getId() + "</b> | " + statusText + "\n\n" +
                        "👤 User: <code>" + t.getChatId() + "</code>\n" +
                        "💬 " + com.worldatlas.bot.service.Html.escape(t.getText().length() > 100 ? t.getText().substring(0, 100) + "..." : t.getText()) + "\n" +
                        "📅 " + t.getCreatedAt().format(java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm"));

                    if (t.isAnswered() && t.getAdminReply() != null) {
                        body += "\n\n✅ <b>Reply:</b> " + com.worldatlas.bot.service.Html.escape(t.getAdminReply());
                    }

                    SendMessage msg = new SendMessage();
                    msg.setChatId(chatId);
                    msg.setText(body);
                    msg.setParseMode("HTML");

                    InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
                    List<List<InlineKeyboardButton>> keyboard = new ArrayList<>();

                    List<InlineKeyboardButton> row1 = new ArrayList<>();
                    row1.add(createInlineButton("💬 " + ("en".equals(lang) ? "Reply" : "Ответить"), "ticket_reply_" + t.getId()));
                    keyboard.add(row1);

                    List<InlineKeyboardButton> row2 = new ArrayList<>();
                    row2.add(createInlineButton("🆕 " + ("en".equals(lang) ? "New" : "Новое"), "ticket_status_" + t.getId() + "_NEW"));
                    row2.add(createInlineButton("⏳ " + ("en".equals(lang) ? "In Progress" : "В процессе"), "ticket_status_" + t.getId() + "_IN_PROGRESS"));
                    row2.add(createInlineButton("✅ " + ("en".equals(lang) ? "Resolved" : "Решено"), "ticket_status_" + t.getId() + "_RESOLVED"));
                    keyboard.add(row2);

                    markup.setKeyboard(keyboard);
                    msg.setReplyMarkup(markup);

                    bot.execute(msg);
                }

                sendMsg(chatId, "en".equals(lang) ?
                    "📨 Showing last " + count + " tickets." :
                    "📨 Показано последних " + count + " обращений.");
            } catch (Exception e) {
                sendMsg(chatId, "❌ " + e.getMessage());
            }
            return true;
        }

        return false;
    }

}
