package com.worldatlas.bot.service;

import com.worldatlas.bot.entity.User;

import java.util.List;

/** Пользовательское соглашение: один текст для бота и мини-приложения. */
public final class Terms {
    private Terms() {}

    /** Увеличьте, если меняете правила по существу: всех попросят принять их заново. */
    public static final int VERSION = 1;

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

    /** Текст для сообщения в Telegram (HTML). */
    public static String html(boolean en) {
        StringBuilder out = new StringBuilder("📄 <b>").append(title(en)).append("</b>");
        for (Section s : sections(en)) {
            out.append("\n\n<b>").append(Html.escape(s.heading())).append("</b>\n").append(Html.escape(s.body()));
        }
        return out.toString();
    }

    private static final List<Section> RU = List.of(
        new Section("О сервисе", "WorldTimeMap — бот и мини-приложение: время в городах, погода, напоминания. Все функции бесплатны."),
        new Section("Фотографии и описания городов", "Они автоматически берутся из Википедии и Wikimedia Commons и вручную не проверяются. Фото может быть неточным, устаревшим или показывать другое место. Права на материалы принадлежат их авторам."),
        new Section("Точность данных", "Время, часовые пояса, погода (OpenWeatherMap), восход и закат могут содержать ошибки. Для рейсов, экзаменов и важных встреч проверяйте их по официальным источникам."),
        new Section("Какие данные хранятся", "Ваш ID, имя и ник в Telegram, настройки, домашний город, избранное, свои города, напоминания, обращения в поддержку с картинками и статистика использования. Чтобы удалить данные, напишите в /support."),
        new Section("Правила", "Не рассылайте спам, незаконные, оскорбительные или чужие личные материалы. Не пытайтесь взломать или перегрузить бота. За нарушение возможна блокировка."),
        new Section("Донаты", "Поддержка звёздами Telegram добровольная. Вопросы по оплате и возврату: /paysupport."),
        new Section("Ответственность", "Бот работает «как есть» и иногда может быть недоступен. Если правила изменятся по существу, мы попросим принять их снова."));

    private static final List<Section> EN = List.of(
        new Section("The service", "WorldTimeMap is a bot and mini app: time in cities, weather, reminders. All features are free."),
        new Section("City photos and descriptions", "They are taken automatically from Wikipedia and Wikimedia Commons and are not checked by hand. A photo may be inaccurate, outdated or show another place. Rights belong to the authors."),
        new Section("Accuracy", "Time, time zones, weather (OpenWeatherMap), sunrise and sunset may contain errors. For flights, exams and important meetings, check official sources."),
        new Section("Data we store", "Your Telegram ID, name and username, settings, home city, favorites, custom cities, reminders, support messages with images, and usage statistics. To delete your data, write to /support."),
        new Section("Rules", "Do not send spam or illegal, abusive or other people's private material. Do not try to hack or overload the bot. Violations may lead to a ban."),
        new Section("Donations", "Support with Telegram Stars is voluntary. Payment and refund questions: /paysupport."),
        new Section("Liability", "The bot is provided as is and may sometimes be unavailable. If the rules change materially, we will ask you to accept them again."));
}
