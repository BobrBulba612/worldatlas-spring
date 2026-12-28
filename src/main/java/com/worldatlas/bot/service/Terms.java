package com.worldatlas.bot.service;

import com.worldatlas.bot.entity.User;

import java.util.ArrayList;
import java.util.List;

/** Пользовательское соглашение: один текст для бота и мини-приложения. */
public final class Terms {
    private Terms() {}

    /** Увеличьте, если меняете правила по существу: всех попросят принять их заново. */
    public static final int VERSION = 3;

    public record Section(String heading, String body) {}

    public static boolean accepted(User user) {
        return user != null && user.getTermsVersion() != null && user.getTermsVersion() >= VERSION;
    }

    public static String title(boolean en) {
        return en ? "Terms of use" : "Пользовательское соглашение";
    }

    public static List<Section> sections(boolean en) {
        return en ? EN : RU;
    }

    /** Telegram принимает не больше 4096 символов в сообщении. */
    private static final int MESSAGE_LIMIT = 4000;

    /** Короткая суть перед кнопкой «Принимаю». */
    public static String summary(boolean en) {
        return en
            ? "📄 <b>Terms of use</b>\n\nBefore you start:\n• city photos come from Wikipedia and may be inaccurate;\n• check time and weather before important events;\n• the bot stores your Telegram ID, name, username, settings and support chat;\n• the servers are outside Russia;\n• /export downloads your data, /delete_my_data erases it;\n• no spam or other people's private data.\n\nPressing “I accept” means you agree to the full terms and to the processing of this data."
            : "📄 <b>Пользовательское соглашение</b>\n\nПеред началом:\n• фото городов взяты из Википедии и могут быть неточными;\n• перед важными событиями проверяйте время и погоду;\n• бот хранит ваш ID, имя, ник в Telegram, настройки и чат поддержки;\n• серверы находятся за пределами России;\n• /export — скачать свои данные, /delete_my_data — удалить;\n• без спама и чужих личных данных.\n\nНажимая «Принимаю», вы соглашаетесь с полным текстом и с обработкой этих данных.";
    }

    /** Полный текст для Telegram (HTML), разрезанный по разделам на сообщения. */
    public static List<String> messages(boolean en) {
        List<String> parts = new ArrayList<>();
        StringBuilder out = new StringBuilder("📄 <b>").append(title(en)).append("</b>");
        for (Section s : sections(en)) {
            String block = "\n\n<b>" + Html.escape(s.heading()) + "</b>\n" + Html.escape(s.body());
            if (out.length() + block.length() > MESSAGE_LIMIT) {
                parts.add(out.toString());
                out = new StringBuilder(block.strip());
            } else {
                out.append(block);
            }
        }
        parts.add(out.toString());
        return parts;
    }

    /** Та же страница для браузера: ссылку на неё указывают в BotFather. */
    public static String page(boolean en) {
        StringBuilder out = new StringBuilder("<!doctype html><html lang=\"").append(en ? "en" : "ru")
            .append("\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>WorldTimeMap: ")
            .append(title(en))
            .append("</title><style>body{font:16px/1.6 system-ui,sans-serif;max-width:70ch;margin:0 auto;padding:24px 16px}h1{font-size:26px}h2{font-size:18px;margin:24px 0 4px}</style></head><body>")
            .append("<p><a href=\"?lang=").append(en ? "ru\">Русский" : "en\">English").append("</a></p><h1>WorldTimeMap: ")
            .append(title(en)).append("</h1>");
        for (Section s : sections(en)) {
            out.append("<h2>").append(Html.escape(s.heading())).append("</h2><p>").append(Html.escape(s.body())).append("</p>");
        }
        return out.append("</body></html>").toString();
    }

    private static final List<Section> RU = List.of(
        new Section("1. Кто и о чём",
            "Это соглашение между вами и разработчиком бота @WorldTimeMapBot (далее — «разработчик»). Оно действует для бота и мини-приложения WorldTimeMap (далее — «сервис»). Связаться с разработчиком: команда /support."),
        new Section("2. Принятие",
            "Нажимая «Принимаю», вы подтверждаете, что прочитали соглашение, согласны с ним и даёте согласие на обработку данных, перечисленных в разделе 7. Без этого доступны только соглашение, поддержка, вопросы по оплате, выгрузка и удаление данных. Если по законам вашей страны вы ещё не можете сами давать такое согласие, пользуйтесь сервисом только с разрешения родителей или законных представителей."),
        new Section("3. Что делает сервис",
            "Показывает время и погоду в городах, разницу во времени, карту дня и ночи, подбирает время встречи, присылает напоминания и утренние сводки, позволяет написать в поддержку. Все функции бесплатны. Разработчик может добавлять, менять и убирать функции, а также изредка присылать сообщения о новостях сервиса."),
        new Section("4. Фотографии и описания",
            "Фотографии и описания мест автоматически берутся из Википедии и Wikimedia Commons и вручную не проверяются. Они могут быть неточными, устаревшими или показывать другое место. Права на них принадлежат их авторам и распространяются на условиях, указанных на страницах этих проектов. Если вы считаете, что материал нарушает ваши права, напишите в /support."),
        new Section("5. Точность данных",
            "Время, часовые пояса, погода, восход и закат, праздники и разница во времени могут содержать ошибки и задержки. Напоминания могут прийти позже или не прийти из-за сбоев. Не полагайтесь на сервис там, где ошибка стоит дорого: перелёты, экзамены, лекарства, работа, встречи. Проверяйте по официальным источникам."),
        new Section("6. Правила поведения",
            "Нельзя: рассылать спам; отправлять незаконные, оскорбительные материалы и материалы с насилием; присылать чужие персональные данные и личные фото без разрешения; выдавать себя за другого; пытаться взломать, перегрузить или обойти ограничения сервиса; использовать его для автоматических массовых запросов. За нарушение разработчик может ограничить доступ или заблокировать."),
        new Section("7. Какие данные хранятся",
            "Из Telegram: ваш ID, имя, фамилия и ник. То, что вы задаёте сами: язык и настройки, домашний город и его часовой пояс, избранное, свои города, напоминания и их текст, время утренней сводки. Переписка с поддержкой: тексты и ссылки на картинки, хранящиеся в Telegram. Служебное: отметка о принятии соглашения, шаг начатого диалога, статистика использованных команд, роль и блокировка, общее число посещений мини-приложения. Если вы выбираете дом на карте или отправляете боту геопозицию, эта точка хранится с точностью около 1 км, пока вы не измените или не удалите дом. Сам сервис ваше местоположение не определяет и не запрашивает номер телефона и платёжные реквизиты."),
        new Section("8. Зачем и кто видит",
            "Данные нужны только для работы сервиса: отвечать вам, присылать напоминания и сводки, помогать через поддержку, защищаться от спама и находить ошибки. Разработчик не продаёт их и не использует для рекламы. Разработчик и назначенные им сотрудники видят ваше имя, ник, ID, роль и переписку с поддержкой."),
        new Section("9. Другие сервисы",
            "Сервис работает на серверах Render, база данных — в Neon; они находятся за пределами России, и ваши данные передаются и хранятся там. Сообщения и оплата идут через Telegram. Сервису погоды OpenWeatherMap передаются названия и координаты городов и выбранной вами точки, TimeAPI.io — координаты городов и выбранной вами точки, Nager.Date — код страны; ваш ID им не передаётся. Фотографии мини-приложение загружает из Википедии и Wikimedia напрямую, поэтому они могут видеть ваш IP-адрес. Сообщения об ошибках могут отправляться в Sentry и разработчику. У этих сервисов свои правила."),
        new Section("10. Сколько хранятся",
            "Пока вы пользуетесь сервисом и не удалили данные, либо пока сервис работает. Копия сообщений в поддержку приходит сотрудникам в Telegram, а технические журналы сервера и сведения о платежах ведутся отдельно от базы."),
        new Section("11. Ваши права",
            "/export — получить файл с вашими данными. /delete_my_data — удалить их из базы. После удаления могут остаться: копии сообщений в поддержку в чатах сотрудников, записи о платежах, технические журналы, общие счётчики посещений без ваших имён, а у заблокированных и сотрудников — отметка о блокировке или роль. Исправить настройки можно в боте и мини-приложении; по остальным вопросам о данных, включая отзыв согласия, пишите в /support."),
        new Section("12. Донаты и возвраты",
            "Поддержка звёздами Telegram добровольная и не открывает платных функций: вы получаете только отметку донатера. По вопросам оплаты и возврата пишите /paysupport. Просьбы о возврате разбирает разработчик; поддержка Telegram с платежами в этом боте не помогает."),
        new Section("13. Ответственность",
            "Сервис предоставляется «как есть», без гарантий бесперебойной работы и точности. В пределах, разрешённых законом, разработчик не отвечает за убытки из-за ошибок, перерывов в работе и потери данных. Это не ограничивает права, которые закон не позволяет ограничить."),
        new Section("14. Изменения и прекращение",
            "Если соглашение меняется по существу, сервис попросит принять его заново. Вы можете перестать пользоваться сервисом в любой момент и удалить данные. Разработчик может приостановить или закрыть сервис."));

    private static final List<Section> EN = List.of(
        new Section("1. Parties",
            "This agreement is between you and the developer of the @WorldTimeMapBot bot (the developer). It covers the WorldTimeMap bot and mini app (the service). To contact the developer, use /support."),
        new Section("2. Acceptance",
            "By pressing “I accept” you confirm that you have read this agreement, agree to it and consent to the processing of the data listed in section 7. Without this you can only read the terms, contact support, ask about payments, and export or delete your data. If the law of your country does not let you give such consent yourself, use the service only with permission from a parent or legal guardian."),
        new Section("3. What the service does",
            "It shows time and weather in cities, time differences and a day and night map, helps to pick a meeting time, sends reminders and morning summaries, and lets you write to support. All features are free. The developer may add, change or remove features and may occasionally send news about the service."),
        new Section("4. Photos and descriptions",
            "Photos and descriptions of places are taken automatically from Wikipedia and Wikimedia Commons and are not checked by hand. They may be inaccurate, outdated or show another place. Rights belong to their authors under the licences shown on those projects. If you believe something violates your rights, write to /support."),
        new Section("5. Accuracy",
            "Time, time zones, weather, sunrise and sunset, holidays and time differences may contain errors or delays. Reminders may arrive late or not at all because of failures. Do not rely on the service where a mistake is costly: flights, exams, medicines, work, meetings. Check official sources."),
        new Section("6. Rules",
            "You must not: send spam; send illegal, abusive or violent material; send other people's personal data or private photos without permission; impersonate others; try to hack, overload or get around the limits of the service; use it for automated bulk requests. The developer may restrict or block access for violations."),
        new Section("7. Data we store",
            "From Telegram: your ID, first name, last name and username. What you set yourself: language and settings, home city and its time zone, favorites, custom cities, reminders and their text, morning summary time. Support conversations: texts and references to images stored in Telegram. Technical: acceptance of these terms, the step of an unfinished dialog, command statistics, role and ban, the total number of mini app visits. If you choose your home on the map or send the bot a location, that point is stored, rounded to about 1 km, until you change or remove your home. The service never reads your location by itself and does not ask for your phone number or payment details."),
        new Section("8. Why and who sees it",
            "The data is used only to run the service: to answer you, send reminders and summaries, help through support, protect against spam and find errors. The developer does not sell it or use it for advertising. The developer and appointed staff can see your name, username, ID, role and support conversations."),
        new Section("9. Other services",
            "The service runs on Render servers and the database is hosted by Neon; both are outside Russia, and your data is transferred to and stored there. Messages and payments go through Telegram. The OpenWeatherMap weather service receives city names, their coordinates and the point you choose, TimeAPI.io receives the coordinates of cities and of the point you choose, Nager.Date receives a country code; your ID is not sent to them. The mini app loads photos directly from Wikipedia and Wikimedia, so they may see your IP address. Error reports may be sent to Sentry and to the developer. These services have their own rules."),
        new Section("10. How long",
            "While you use the service and have not deleted your data, or while the service operates. Copies of support messages are delivered to staff in Telegram, and server logs and payment records are kept apart from the database."),
        new Section("11. Your rights",
            "/export sends you a file with your data. /delete_my_data erases it from the database. After that the following may remain: copies of support messages in staff chats, payment records, server logs, visit counters without your name, and for banned users and staff the ban or role. You can correct your settings in the bot and mini app; for other data questions, including withdrawing consent, write to /support."),
        new Section("12. Donations and refunds",
            "Support with Telegram Stars is voluntary and unlocks no paid features: you only get a supporter badge. For payment and refund questions send /paysupport. The developer handles refund requests; Telegram support cannot help with payments in this bot."),
        new Section("13. Liability",
            "The service is provided as is, with no guarantee of uninterrupted operation or accuracy. To the extent the law allows, the developer is not liable for losses caused by errors, downtime or data loss. This does not limit rights that the law does not allow to limit."),
        new Section("14. Changes and termination",
            "If the agreement changes materially, the service will ask you to accept it again. You may stop using the service and delete your data at any time. The developer may suspend or close the service."));
}
