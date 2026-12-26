package com.worldatlas.bot.bot;

import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.service.UserDataService;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.objects.InputFile;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

/**
 * /export и /delete_my_data. Работают до принятия соглашения и у заблокированных:
 * право забрать и удалить свои данные от этого не зависит.
 */
class DataCommands extends BotModule {
    private static final long CONFIRM_SECONDS = 600;

    DataCommands(WorldAtlasBot bot) {
        super(bot);
    }

    boolean handleCommand(long chatId, String text, String telegramLanguage) {
        boolean export = text.equals("/export");
        if (!export && !text.equals("/delete_my_data")) return false;
        if (!rateLimitService.checkGlobalRateLimit(chatId)) return true;
        boolean en = english(chatId, telegramLanguage);
        userStates.remove(chatId);
        if (export) {
            sendExport(chatId, en);
            return true;
        }
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        markup.setKeyboard(List.of(
            List.of(createInlineButton(en ? "🗑 Delete everything" : "🗑 Удалить всё",
                "data_delete:" + Instant.now().getEpochSecond())),
            List.of(createInlineButton(en ? "Cancel" : "Отмена", "data_keep"))));
        sendMsg(chatId, en
            ? "<b>Delete your data?</b>\n\nSettings, home city, favorites, custom cities, reminders, the morning summary, the support chat and statistics will be erased for good. A supporter badge is removed too.\n\nIf you are banned or are a staff member, only the ban or the role stays.\n\nWant a copy first? Send /export."
            : "<b>Удалить ваши данные?</b>\n\nНастройки, домашний город, избранное, свои города, напоминания, утренняя сводка, чат поддержки и статистика будут стёрты без восстановления. Отметка донатера тоже пропадёт.\n\nЕсли вы заблокированы или вы сотрудник, останется только блокировка или роль.\n\nНужна копия — сначала отправьте /export.", markup);
        return true;
    }

    boolean handleButton(long chatId, int messageId, String data, String callbackId, String telegramLanguage) {
        if (!data.startsWith("data_")) return false;
        answerCallback(callbackId);
        boolean en = english(chatId, telegramLanguage);
        if (data.equals("data_keep")) {
            editMessageText(chatId, messageId, en ? "Nothing was deleted." : "Ничего не удалено.");
            return true;
        }
        if (!data.startsWith("data_delete:") || expired(data.substring("data_delete:".length()))) {
            editMessageText(chatId, messageId, en
                ? "This button has expired. Send /delete_my_data again."
                : "Кнопка устарела. Отправьте /delete_my_data ещё раз.");
            return true;
        }
        try {
            bot.deleteUserData(chatId);
        } catch (Exception e) {
            log.error("Data deletion failed: {}", e.getMessage());
            editMessageText(chatId, messageId, en
                ? "Could not delete the data. Write to /support."
                : "Не получилось удалить данные. Напишите в /support.");
            return true;
        }
        editMessageText(chatId, messageId, en
            ? "✅ Your data is deleted. If you write to the bot again, it will start from scratch."
            : "✅ Ваши данные удалены. Если напишете боту снова, всё начнётся с чистого листа.");
        return true;
    }

    private static boolean expired(String seconds) {
        try {
            return Instant.now().getEpochSecond() - Long.parseLong(seconds) > CONFIRM_SECONDS;
        } catch (NumberFormatException e) {
            return true;
        }
    }

    /** Без findOrCreate: запрос на удаление не должен заводить новую запись. */
    private boolean english(long chatId, String telegramLanguage) {
        User user = userService.getUser(chatId);
        if (user != null) return "en".equals(user.getLanguage());
        return telegramLanguage != null && !telegramLanguage.startsWith("ru");
    }

    private void sendExport(long chatId, boolean en) {
        try {
            byte[] file = bot.userDataService.export(chatId, en).getBytes(StandardCharsets.UTF_8);
            SendDocument document = new SendDocument();
            document.setChatId(String.valueOf(chatId));
            document.setDocument(new InputFile(new ByteArrayInputStream(file), "worldtimemap-data.txt"));
            document.setCaption(en ? "📦 Your data" : "📦 Ваши данные");
            bot.execute(document);
        } catch (Exception e) {
            log.error("Data export failed: {}", e.getMessage());
            sendMsg(chatId, en ? "Could not prepare the file. Write to /support." : "Не получилось собрать файл. Напишите в /support.");
        }
    }
}
