package com.worldatlas.bot.bot;

import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;

import java.util.ArrayList;
import java.util.List;

/** Ссылки на приложения. Свои адреса задаются переменными DOWNLOAD_ANDROID, DOWNLOAD_WINDOWS, DOWNLOAD_LINUX. */
class DownloadCommands extends BotModule {

    DownloadCommands(WorldAtlasBot bot) {
        super(bot);
    }

    boolean handleCommand(long chatId, String text, String lang, boolean privateChat) {
        if (!text.equals("/app") && !text.equals("/app_logout")) return false;
        boolean en = "en".equals(lang);
        if (!privateChat) return true;
        if (text.equals("/app_logout")) {
            bot.desktopAuth.logout(chatId);
            sendMsg(chatId, en ? "🔒 Signed out on all computers." : "🔒 Вы вышли на всех компьютерах.");
        } else if (!bot.featureFlagService.isNewVersion(chatId)) {
            sendMsg(chatId, en ? "🧪 This feature is not open yet." : "🧪 Эта функция пока закрыта.");
        } else {
            sendMsg(chatId, (en ? "💻 <b>Desktop app code</b>\n\n" : "💻 <b>Код для приложения на компьютере</b>\n\n")
                + "<code>" + bot.desktopAuth.newCode(chatId) + "</code>\n\n"
                + (en ? "Valid for 5 minutes, works once. Never send it to anyone: it opens your account.\n/app_logout signs out everywhere."
                      : "Действует 5 минут, один раз. Никому не отправляйте: код открывает ваш аккаунт.\n/app_logout — выйти везде."));
        }
        return true;
    }

    private static String link(String platform, String fallback) {
        String value = System.getenv("DOWNLOAD_" + platform);
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    void menu(long chatId, String lang) {
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();
        rows.add(List.of(createInlineButton("💻 Windows", "download_windows")));
        rows.add(List.of(createInlineButton("📱 Android", "download_android")));
        rows.add(List.of(createInlineButton("🐧 Linux", "download_linux")));
        markup.setKeyboard(rows);
        String text = "en".equals(lang) ? "📥 <b>Download WorldTimeMap App</b>\n\nChoose your platform:" : "📥 <b>Скачать приложение WorldTimeMap</b>\n\nВыберите вашу платформу:";
        sendMsg(chatId, text, markup);
    }

    void send(Long chatId, String data, String lang, InlineKeyboardMarkup back) {
        boolean en = "en".equals(lang);
        String android = link("ANDROID", "https://drive.google.com/file/d/1cHzF9ba-91bKSv_3G7Wn7-fEfNPDHETR/view");
        String windows = link("WINDOWS", "https://drive.google.com/file/d/1H_-f3yTqhGvstVwLw37paltGU5TQHgWD/view");
        String linux = link("LINUX", "https://drive.google.com/file/d/1RcrcCoRjAmLccIXpkgn0__2JW7QDdAWS/view");
        String txt;
        if ("download_windows".equals(data)) {
            txt = en
                ? "\ud83d\udcbb <b>Windows</b>\n\n\ud83d\udce5 <a href=\"" + windows + "\">Download installer (.exe)</a>\n\n1. Open the link and press Download\n2. Run the file\n3. Follow setup and launch"
                : "\ud83d\udcbb <b>Windows</b>\n\n\ud83d\udce5 <a href=\"" + windows + "\">\u0421\u043a\u0430\u0447\u0430\u0442\u044c \u0443\u0441\u0442\u0430\u043d\u043e\u0432\u0449\u0438\u043a (.exe)</a>\n\n1. \u041e\u0442\u043a\u0440\u043e\u0439\u0442\u0435 \u0441\u0441\u044b\u043b\u043a\u0443 \u0438 \u043d\u0430\u0436\u043c\u0438\u0442\u0435 \u0421\u043a\u0430\u0447\u0430\u0442\u044c\n2. \u0417\u0430\u043f\u0443\u0441\u0442\u0438\u0442\u0435 \u0444\u0430\u0439\u043b\n3. \u0421\u043b\u0435\u0434\u0443\u0439\u0442\u0435 \u0443\u0441\u0442\u0430\u043d\u043e\u0432\u043a\u0435 \u0438 \u0437\u0430\u043f\u0443\u0441\u0442\u0438\u0442\u0435";
        } else if ("download_android".equals(data)) {
            txt = en
                ? "\ud83d\udcf1 <b>Android</b>\n\n\ud83d\udce5 <a href=\"" + android + "\">Download APK</a>\n\n1. Open the link and download the file\n2. Allow install from unknown sources\n3. Open the APK and install"
                : "\ud83d\udcf1 <b>Android</b>\n\n\ud83d\udce5 <a href=\"" + android + "\">\u0421\u043a\u0430\u0447\u0430\u0442\u044c APK</a>\n\n1. \u041e\u0442\u043a\u0440\u043e\u0439\u0442\u0435 \u0441\u0441\u044b\u043b\u043a\u0443 \u0438 \u0441\u043a\u0430\u0447\u0430\u0439\u0442\u0435 \u0444\u0430\u0439\u043b\n2. \u0420\u0430\u0437\u0440\u0435\u0448\u0438\u0442\u0435 \u0443\u0441\u0442\u0430\u043d\u043e\u0432\u043a\u0443 \u0438\u0437 \u043d\u0435\u0438\u0437\u0432\u0435\u0441\u0442\u043d\u044b\u0445 \u0438\u0441\u0442\u043e\u0447\u043d\u0438\u043a\u043e\u0432\n3. \u041e\u0442\u043a\u0440\u043e\u0439\u0442\u0435 APK \u0438 \u0443\u0441\u0442\u0430\u043d\u043e\u0432\u0438\u0442\u0435";
        } else {
            txt = en
                ? "\ud83d\udc27 <b>Linux</b>\n\n\ud83d\udce5 <a href=\"" + linux + "\">Download AppImage / archive</a>\n\n1. Open the link and download\n2. Make it executable: <code>chmod +x file</code>\n3. Run it"
                : "\ud83d\udc27 <b>Linux</b>\n\n\ud83d\udce5 <a href=\"" + linux + "\">\u0421\u043a\u0430\u0447\u0430\u0442\u044c AppImage / \u0430\u0440\u0445\u0438\u0432</a>\n\n1. \u041e\u0442\u043a\u0440\u043e\u0439\u0442\u0435 \u0441\u0441\u044b\u043b\u043a\u0443 \u0438 \u0441\u043a\u0430\u0447\u0430\u0439\u0442\u0435\n2. \u0421\u0434\u0435\u043b\u0430\u0439\u0442\u0435 \u0444\u0430\u0439\u043b \u0438\u0441\u043f\u043e\u043b\u043d\u044f\u0435\u043c\u044b\u043c: <code>chmod +x \u0444\u0430\u0439\u043b</code>\n3. \u0417\u0430\u043f\u0443\u0441\u0442\u0438\u0442\u0435 \u0435\u0433\u043e";
        }
        sendMsg(chatId, txt, back);
    }
}
