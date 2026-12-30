package com.worldatlas.bot.bot;

/** Длинные тексты команд бота. */
final class BotTexts {
    private BotTexts() {}

    static String about(String lang) {
        return "en".equals(lang) ?
            "🤖 <b>About WorldTimeMap Bot</b>\n" +
            "\n" +
            "👨‍💻 <b>Creator:</b> @BobrArbuz\n" +
            "\n" +
            "📅 <b>History:</b>\n" +
            "• May 15, 2026 — development started\n" +
            "• August 26, 2026 — Mini App launched\n" +
            "• September 5, 2026 — moved to Render\n" +
            "• October 13, 2026 — first city database\n" +
            "• October 16, 2026 — cities and weather website\n" +
            "• December 2026 — Wikipedia photos, Neon database, faster bot\n" +
            "\n" +
            "🌐 <b>Data sources:</b>\n" +
            "• OpenWeatherMap — weather, sunrise and sunset, city search\n" +
            "• TimeAPI.io and the Java timezone database — time\n" +
            "• Wikipedia / Wikimedia — photos of cities and places\n" +
            "• Nager.Date — holidays\n" +
            "\n" +
            "⚙️ <b>Under the hood:</b>\n" +
            "• Java 21, Spring Boot\n" +
            "• Telegram Bot API and Mini Apps\n" +
            "• PostgreSQL on Neon — database\n" +
            "• Render — hosting\n" +
            "• Caffeine — cache\n" +
            "• Sentry — error tracking\n" +
            "\n" +
            "💡 Questions and ideas: /support" :
            "🤖 <b>О боте WorldTimeMap</b>\n" +
            "\n" +
            "👨‍💻 <b>Создатель:</b> @BobrArbuz\n" +
            "\n" +
            "📅 <b>История:</b>\n" +
            "• 15 мая 2026 — начало разработки\n" +
            "• 26 августа 2026 — запуск мини-приложения\n" +
            "• 5 сентября 2026 — переезд на Render\n" +
            "• 13 октября 2026 — первая база городов\n" +
            "• 16 октября 2026 — сайт с городами и погодой\n" +
            "• декабрь 2026 — фото из Wikipedia, база Neon, ускорение бота\n" +
            "\n" +
            "🌐 <b>Откуда данные:</b>\n" +
            "• OpenWeatherMap — погода, восход и закат, поиск городов\n" +
            "• TimeAPI.io и база часовых поясов Java — время\n" +
            "• Wikipedia / Wikimedia — фото городов и мест\n" +
            "• Nager.Date — праздники\n" +
            "\n" +
            "⚙️ <b>Как устроен:</b>\n" +
            "• Java 21, Spring Boot\n" +
            "• Telegram Bot API и Mini Apps\n" +
            "• PostgreSQL на Neon — база данных\n" +
            "• Render — хостинг\n" +
            "• Caffeine — кэш\n" +
            "• Sentry — отслеживание ошибок\n" +
            "\n" +
            "💡 Вопросы и идеи: /support";
    }

    static String help(String lang, String botUsername) {
        return "en".equals(lang) ?
            "📖 <b>WorldTimeMap Bot Help</b>\n" +
            "\n" +
            "Just send a city name: you get its time, date, weather, photos and the difference from your home city.\n" +
            "\n" +
            "<b>Cities:</b>\n" +
            "• /search_city — find a city\n" +
            "• /view_favorites — favorites\n" +
            "• /home city — set home city\n" +
            "• /digest 08:00 — morning summary of your cities\n" +
            "• /worldclock — world clock\n" +
            "• /weather city — weather\n" +
            "\n" +
            "<b>Time:</b>\n" +
            "• /convert city1 city2 time — converter\n" +
            "• /diff city1 city2 — time difference\n" +
            "• /compare — compare cities\n" +
            "• /meeting city1, city2 — plan a meeting\n" +
            "• /remind — create a reminder\n" +
            "• /remind_list — my reminders\n" +
            "• /delete_remind — delete a reminder\n" +
            "\n" +
            "<b>Friends and meetings</b> (new version):\n" +
            "• /friend name, city — save a friend\n" +
            "• /friends — who is good to call now\n" +
            "• /unfriend name — remove\n" +
            "• /invite 15:00 city — meeting link in everyone's time\n" +
            "• /plan city1, city2 — best hours, works in group chats\n" +
            "• /app — sign in to the desktop app, /app_logout — sign out\n" +
            "\n" +
            "<b>Custom cities:</b>\n" +
            "• /create_custom — create\n" +
            "• /list_custom — list\n" +
            "• /delete_custom — delete\n" +
            "• /change_UTC_custom name — change timezone\n" +
            "• /change_name_custom name — rename\n" +
            "\n" +
            "<b>Other:</b>\n" +
            "• /settings — settings\n" +
            "• /lang — language\n" +
            "• /download — the app\n" +
            "• /export — download my data\n" +
            "• /delete_my_data — delete my data\n" +
            "• /terms — terms of use and privacy\n" +
            "• /support — contact support\n" +
            "• /donate — support the project\n" +
            "• /about — about the bot\n" +
            "• /cancel — cancel current action\n" +
            "\n" +
            "📱 <b>Mini App:</b> the \"WorldTimeMap\" button next to the message field. Set your home city and its timezone in the profile.\n" +
            "\n" +
            "🔎 <b>Inline mode:</b> @" + botUsername + " in any chat" :
            "📖 <b>Помощь по боту WorldTimeMap</b>\n" +
            "\n" +
            "Просто напишите название города: бот пришлёт время, дату, погоду, фото и разницу с домашним городом.\n" +
            "\n" +
            "<b>Города:</b>\n" +
            "• /search_city — найти город\n" +
            "• /view_favorites — избранное\n" +
            "• /home город — задать домашний город\n" +
            "• /digest 08:00 — утренняя сводка по городам\n" +
            "• /worldclock — мировые часы\n" +
            "• /weather город — погода\n" +
            "\n" +
            "<b>Время:</b>\n" +
            "• /convert город1 город2 время — конвертер\n" +
            "• /diff город1 город2 — разница во времени\n" +
            "• /compare — сравнить города\n" +
            "• /meeting город1, город2 — подобрать время встречи\n" +
            "• /remind — создать напоминание\n" +
            "• /remind_list — мои напоминания\n" +
            "• /delete_remind — удалить напоминание\n" +
            "\n" +
            "<b>Друзья и встречи</b> (новая версия):\n" +
            "• /friend имя, город — запомнить друга\n" +
            "• /friends — кому удобно позвонить\n" +
            "• /unfriend имя — удалить\n" +
            "• /invite 15:00 город — ссылка на встречу во времени каждого\n" +
            "• /plan город1, город2 — лучшие часы, работает и в группах\n" +
            "• /app — вход в приложение на компьютере, /app_logout — выйти\n" +
            "\n" +
            "<b>Свои города:</b>\n" +
            "• /create_custom — создать\n" +
            "• /list_custom — список\n" +
            "• /delete_custom — удалить\n" +
            "• /change_UTC_custom имя — изменить часовой пояс\n" +
            "• /change_name_custom имя — переименовать\n" +
            "\n" +
            "<b>Прочее:</b>\n" +
            "• /settings — настройки\n" +
            "• /lang — язык\n" +
            "• /download — приложение\n" +
            "• /export — скачать мои данные\n" +
            "• /delete_my_data — удалить мои данные\n" +
            "• /terms — соглашение и данные\n" +
            "• /support — написать в поддержку\n" +
            "• /donate — поддержать проект\n" +
            "• /about — о боте\n" +
            "• /cancel — отменить действие\n" +
            "\n" +
            "📱 <b>Мини-приложение:</b> кнопка «WorldTimeMap» рядом с полем ввода. Домашний город и его часовой пояс задаются в профиле.\n" +
            "\n" +
            "🔎 <b>Inline-режим:</b> @" + botUsername + " в любом чате";
    }
}
