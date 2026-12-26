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

/** Общее для разделов бота: сервисы и отправка сообщений. */
abstract class BotModule {
    protected static final Logger log = LoggerFactory.getLogger(BotModule.class);
    protected final WorldAtlasBot bot;
    protected final UserService userService;
    protected final CityService cityService;
    protected final ReminderService reminderService;
    protected final SupportService supportService;
    protected final RateLimitService rateLimitService;
    protected final String botToken;
    protected final com.worldatlas.bot.service.UserStates userStates;
    protected final String ownerSecretKey;

    BotModule(WorldAtlasBot bot) {
        this.bot = bot;
        this.userService = bot.userService;
        this.cityService = bot.cityService;
        this.reminderService = bot.reminderService;
        this.supportService = bot.supportService;
        this.rateLimitService = bot.rateLimitService;
        this.botToken = bot.botToken;
        this.userStates = bot.userStates;
        this.ownerSecretKey = bot.ownerSecretKey;
    }

    void notifyAdmin(String message) {
        bot.notifyAdmin(message);
    }

    InlineKeyboardButton createInlineButton(String text, String callbackData) {
        return bot.createInlineButton(text, callbackData);
    }

    ReplyKeyboardMarkup getMainMenuKeyboard(String lang) {
        return bot.getMainMenuKeyboard(lang);
    }

    void handleDownloadCallback(Long chatId, String data, String lang) {
        bot.handleDownloadCallback(chatId, data, lang);
    }

    void logCommandUsage(String command, Long chatId) {
        bot.logCommandUsage(command, chatId);
    }

    void sendMsg(long chatId, String text) {
        bot.sendMsg(chatId, text);
    }

    void sendMsg(long chatId, String text, ReplyKeyboardMarkup markup) {
        bot.sendMsg(chatId, text, markup);
    }

    void sendMsg(long chatId, String text, InlineKeyboardMarkup markup) {
        bot.sendMsg(chatId, text, markup);
    }

    void editMessageText(long chatId, int messageId, String text, InlineKeyboardMarkup markup) {
        bot.editMessageText(chatId, messageId, text, markup);
    }

    void editMessageText(long chatId, int messageId, String text) {
        bot.editMessageText(chatId, messageId, text);
    }

    void answerCallback(String callbackId) {
        bot.answerCallback(callbackId);
    }
}
