package com.worldatlas.bot.bot;

import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.service.Terms;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;

import java.util.List;

/** Пока человек не принял правила, бот показывает их вместо ответа. */
class TermsGate extends BotModule {
    TermsGate(WorldAtlasBot bot) {
        super(bot);
    }

    /** true — сообщение обработано здесь и дальше идти не должно. */
    boolean blocksMessage(Message message) {
        long chatId = message.getChatId();
        String text = message.getText() == null ? "" : message.getText().trim();
        User user = userService.findOrCreate(chatId, message.getFrom().getUserName(), message.getFrom().getFirstName(), message.getFrom().getLastName());
        if (user == null || user.isBanned()) return false;
        if (text.equals("/terms")) {
            show(chatId, "en".equals(user.getLanguage()), !Terms.accepted(user));
            return true;
        }
        // поддержка и вопросы по оплате доступны и без согласия
        if (Terms.accepted(user) || text.equals("/paysupport") || text.startsWith("/support")) return false;
        if (!rateLimitService.checkGlobalRateLimit(chatId)) return true;
        String code = message.getFrom().getLanguageCode();
        if (user.getTermsVersion() == null && code != null && !code.startsWith("ru")) {
            userService.setLanguage(chatId, "en");
            show(chatId, true, true);
        } else {
            show(chatId, "en".equals(user.getLanguage()), true);
        }
        return true;
    }

    boolean handleButton(long chatId, int messageId, String data, User user, String callbackId) {
        if (data.equals("terms_accept")) {
            user.setTermsVersion(Terms.VERSION);
            userService.saveUser(user);
            answerCallback(callbackId);
            editMessageText(chatId, messageId, "en".equals(user.getLanguage())
                ? "✅ Thank you, the terms are accepted. Press /start to begin."
                : "✅ Спасибо, правила приняты. Нажмите /start, чтобы начать.");
            return true;
        }
        if (data.startsWith("terms_lang_")) {
            String lang = data.endsWith("en") ? "en" : "ru";
            userService.setLanguage(chatId, lang);
            answerCallback(callbackId);
            show(chatId, "en".equals(lang), true);
            return true;
        }
        if (Terms.accepted(user)) return false;
        answerCallback(callbackId);
        show(chatId, "en".equals(user.getLanguage()), true);
        return true;
    }

    private void show(long chatId, boolean en, boolean withButtons) {
        if (!withButtons) {
            sendMsg(chatId, Terms.html(en));
            return;
        }
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        markup.setKeyboard(List.of(
            List.of(createInlineButton(en ? "✅ I accept" : "✅ Принимаю", "terms_accept")),
            List.of(createInlineButton(en ? "🇷🇺 Русский" : "🇬🇧 English", en ? "terms_lang_ru" : "terms_lang_en"))));
        sendMsg(chatId, Terms.html(en), markup);
    }
}
