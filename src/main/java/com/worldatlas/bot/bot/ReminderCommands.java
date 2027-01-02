package com.worldatlas.bot.bot;

import com.worldatlas.bot.entity.Reminder;
import com.worldatlas.bot.service.Html;
import com.worldatlas.bot.service.ReminderScheduler;
import com.worldatlas.bot.service.ReminderService;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;

import java.util.ArrayList;
import java.util.List;

import static com.worldatlas.bot.bot.WorldAtlasBot.*;

/** Напоминалки: команды, шаги создания и кнопки. */
class ReminderCommands extends BotModule {
    ReminderCommands(WorldAtlasBot bot) {
        super(bot);
    }

    boolean handleCommand(long chatId, String text, String lang) {
        boolean en = "en".equals(lang);
        if (text.equals("/remind")) {
            logCommandUsage("/remind", chatId);
            if (!reminderService.canAdd(chatId)) {
                sendMsg(chatId, limitText(en));
                return true;
            }
            userStates.put(chatId, STATE_WAITING_REMINDER_CITY);
            sendMsg(chatId, en ? "⏰ <b>Create Reminder</b>\n\nStep 1: Enter the city name:"
                              : "⏰ <b>Создать напоминалку</b>\n\nШаг 1: Введите название города:");
            return true;
        }
        if (text.equals("/remind_list") || text.equals("/my_reminder") || text.equals("/delete_remind")) {
            showList(chatId, en);
            return true;
        }
        return false;
    }

    private String limitText(boolean en) {
        return en ? "❌ You already have " + ReminderService.MAX_PER_USER + " reminders. Delete one in /remind_list."
                  : "❌ У вас уже " + ReminderService.MAX_PER_USER + " напоминалок. Удалите лишнюю в /remind_list.";
    }

    private void showList(long chatId, boolean en) {
        List<Reminder> list = reminderService.list(chatId);
        if (list.isEmpty()) {
            sendMsg(chatId, en ? "You have no reminders. Use /remind to create one."
                              : "Напоминалок нет. Создайте через /remind.");
            return;
        }
        StringBuilder out = new StringBuilder(en ? "⏰ <b>Your reminders</b>" : "⏰ <b>Ваши напоминалки</b>");
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        int n = 1;
        for (Reminder r : list) {
            String note = r.getText() == null ? "" : r.getText();
            if (note.length() > 100) note = note.substring(0, 100) + "…";
            out.append("\n\n").append(n).append(". <b>").append(r.getTime()).append("</b>, ")
               .append(Html.escape(bot.localCityName(r.getCityName(), en ? "en" : "ru"))).append(" (").append(ReminderScheduler.daysText(r.getDays(), en)).append(")\n")
               .append(Html.escape(note));
            rows.add(List.of(createInlineButton((en ? "🗑 Delete " : "🗑 Удалить ") + n + " (" + r.getTime() + ")", "delete_rem:" + r.getId())));
            n++;
        }
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        markup.setKeyboard(rows);
        sendMsg(chatId, out.toString(), markup);
    }

    boolean handleState(long chatId, String text, String state, com.worldatlas.bot.entity.User user, String lang) {
        boolean en = "en".equals(lang);
        if (state.equals(STATE_WAITING_REMINDER_CITY)) {
            String cityName = text.toLowerCase().trim();
            if (customCityService.zoneFor(chatId, cityName, user) != null) {
                userStates.put(chatId, "REMINDER_WAIT_TIME:" + cityName);
                sendMsg(chatId, en ? "⏰ Step 2: Enter the time (e.g., 15:00):" : "⏰ Шаг 2: Введите время (например, 15:00):");
            } else {
                InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
                markup.setKeyboard(List.of(List.of(createInlineButton(en ? "❌ Cancel" : "❌ Отмена", "cancel_reminder"))));
                sendMsg(chatId, en ? "❌ City not found. Try again or cancel." : "❌ Город не найден. Попробуйте снова или отмените.", markup);
            }
            return true;
        }
        if (state.startsWith("REMINDER_WAIT_TIME:")) {
            String cityName = state.substring("REMINDER_WAIT_TIME:".length());
            String time = text.trim();
            if (!time.matches("([01]?\\d|2[0-3]):[0-5]\\d")) {
                sendMsg(chatId, en ? "❌ Invalid time format. Use HH:MM (e.g., 15:00)." : "❌ Неверный формат времени. Используйте ЧЧ:ММ (например, 15:00).");
                return true;
            }
            if (time.length() == 4) time = "0" + time;
            userStates.put(chatId, "REMINDER_WAIT_TEXT:" + cityName + ";;" + time);
            sendMsg(chatId, en ? "⏰ Step 3: Enter the reminder text:" : "⏰ Шаг 3: Введите текст напоминалки:");
            return true;
        }
        if (state.startsWith("REMINDER_WAIT_TEXT:")) {
            String[] parts = state.substring("REMINDER_WAIT_TEXT:".length()).split(";;", 2);
            String note = text.trim();
            if (note.length() > 500) note = note.substring(0, 500);
            userStates.put(chatId, "REMINDER_WAIT_DAYS:" + parts[0] + ";;" + parts[1] + ";;" + note);
            askDays(chatId, en);
            return true;
        }
        if (state.startsWith("REMINDER_WAIT_DAYS:")) {
            String days = text.toLowerCase().trim();
            if (!ReminderScheduler.validateDays(days)) {
                askDays(chatId, en);
                return true;
            }
            String result = create(chatId, state, days, en);
            sendMsg(chatId, result);
            return true;
        }
        return false;
    }

    private void askDays(long chatId, boolean en) {
        String[] codes = {"mon", "tue", "wed", "thu", "fri", "sat", "sun"};
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        List<InlineKeyboardButton> row = new ArrayList<>();
        for (String code : codes) {
            row.add(createInlineButton(ReminderScheduler.daysText(code, en), "day_" + code));
            if (row.size() == 4) {
                rows.add(row);
                row = new ArrayList<>();
            }
        }
        row.add(createInlineButton(en ? "Every day" : "Каждый день", "day_all"));
        rows.add(row);
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        markup.setKeyboard(rows);
        sendMsg(chatId, en ? "⏰ Step 4: Pick a day, or type several (mon, wed, fri):"
                          : "⏰ Шаг 4: Выберите день или напишите несколько (пн, ср, пт):", markup);
    }

    /** Создаёт напоминалку из накопленных шагов и возвращает ответ пользователю. */
    private String create(long chatId, String state, String days, boolean en) {
        String[] parts = state.substring("REMINDER_WAIT_DAYS:".length()).split(";;", 3);
        String zone = customCityService.zoneFor(chatId, parts[0], userService.getUser(chatId));
        boolean created = reminderService.createReminder(chatId, parts[0], parts[1], parts[2], days, zone);
        userStates.remove(chatId);
        if (!created) return limitText(en);
        String daysText = ReminderScheduler.daysText(days, en);
        return en
            ? "✅ Reminder created!\n\n🌍 City: " + Html.escape(parts[0]) + "\n🕐 Time: " + parts[1] + "\n📝 Text: " + Html.escape(parts[2]) + "\n📅 Days: " + daysText
              + "\n\n🔔 Check that notifications for this chat are on, otherwise the reminder arrives silently."
            : "✅ Напоминалка создана!\n\n🌍 Город: " + Html.escape(parts[0]) + "\n🕐 Время: " + parts[1] + "\n📝 Текст: " + Html.escape(parts[2]) + "\n📅 Дни: " + daysText
              + "\n\n🔔 Проверьте, что уведомления этого чата включены, иначе напоминание придёт беззвучно.";
    }

    boolean handleButton(long chatId, int messageId, String data, String lang) {
        boolean en = "en".equals(lang);
        if (data.startsWith("delete_rem:") || data.equals("delete_reminder_btn")) {
            if (data.startsWith("delete_rem:")) {
                reminderService.delete(chatId, Long.parseLong(data.substring("delete_rem:".length())));
                editMessageText(chatId, messageId, en ? "✅ Reminder deleted." : "✅ Напоминалка удалена.");
            }
            showList(chatId, en);
            return true;
        }
        if (data.equals("cancel_reminder")) {
            userStates.remove(chatId);
            editMessageText(chatId, messageId, en ? "✅ Reminder creation cancelled." : "✅ Создание напоминалки отменено.");
            return true;
        }
        if (data.startsWith("day_")) {
            String state = userStates.get(chatId);
            if (state != null && state.startsWith("REMINDER_WAIT_DAYS:")) {
                editMessageText(chatId, messageId, create(chatId, state, data.substring("day_".length()), en));
            }
            return true;
        }
        return false;
    }
}
