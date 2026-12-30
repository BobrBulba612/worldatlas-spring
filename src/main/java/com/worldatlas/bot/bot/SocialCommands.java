package com.worldatlas.bot.bot;

import com.worldatlas.bot.entity.City;
import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.service.FriendService;
import com.worldatlas.bot.service.Html;
import org.telegram.telegrambots.meta.api.objects.Message;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Друзья и их время, ссылка на встречу, подбор часа для группы. */
class SocialCommands extends BotModule {

    SocialCommands(WorldAtlasBot bot) {
        super(bot);
    }

    /** Вызывается раньше соглашения и подписки: приглашение открывает кто угодно, /plan работает в группах. */
    boolean handleEarly(Message message) {
        if (message.getText() == null) return false;
        long chatId = message.getChatId();
        long from = message.getFrom().getId();
        String text = message.getText().trim().replaceFirst("^(/[a-z_]+)@" + java.util.regex.Pattern.quote(bot.getBotUsername()), "$1");
        boolean invite = text.startsWith("/start m_");
        boolean plan = text.equals("/plan") || text.startsWith("/plan ");
        if (!invite && !plan) return false;
        if (!rateLimitService.checkGlobalRateLimit(from)) return true;
        User user = userService.getUser(from);
        String code = message.getFrom().getLanguageCode();
        boolean en = user != null ? "en".equals(user.getLanguage()) : code != null && !code.startsWith("ru");
        if (invite) {
            openInvite(chatId, text.substring("/start m_".length()), user, en);
        } else if (!bot.featureFlagService.isNewVersion(from)) {
            sendMsg(chatId, notYet(en));
        } else {
            plan(chatId, text.substring("/plan".length()).trim(), en);
        }
        return true;
    }

    boolean handleCommand(long chatId, String text, User user, String lang) {
        String command = text.split("\\s+", 2)[0];
        if (!List.of("/friends", "/friend", "/unfriend", "/invite").contains(command)) return false;
        boolean en = "en".equals(lang);
        if (!bot.featureFlagService.isNewVersion(chatId)) {
            sendMsg(chatId, notYet(en));
            return true;
        }
        logCommandUsage(command, chatId);
        String args = text.substring(command.length()).trim();
        switch (command) {
            case "/friend" -> add(chatId, args, en);
            case "/unfriend" -> remove(chatId, args, en);
            case "/invite" -> invite(chatId, args, user, en);
            default -> friends(chatId, user, en);
        }
        return true;
    }

    private static String notYet(boolean en) {
        return en ? "🧪 This feature is not open yet. It will appear in the next version."
                  : "🧪 Эта функция пока закрыта. Она появится в новой версии.";
    }

    private void add(long chatId, String args, boolean en) {
        String[] parts = args.split(",", 2);
        String name = parts[0].trim();
        if (parts.length < 2 || name.isEmpty() || name.length() > 40) {
            sendMsg(chatId, en ? "👥 Format: <code>/friend Anna, London</code>" : "👥 Формат: <code>/friend Аня, Лондон</code>");
            return;
        }
        City city = cityService.findCity(parts[1].trim().toLowerCase());
        if (city == null) {
            sendMsg(chatId, en ? "❌ City not found." : "❌ Город не найден.");
            return;
        }
        if (!bot.friendService.save(chatId, name, city.getName(), city.getTimezone())) {
            sendMsg(chatId, en ? "❌ The list is full (" + FriendService.LIMIT + ")."
                               : "❌ Список заполнен (" + FriendService.LIMIT + ").");
            return;
        }
        sendMsg(chatId, "✅ <b>" + Html.escape(name) + "</b> · " + cityName(city.getName(), en)
            + (en ? "\n\nAll friends: /friends" : "\n\nВсе друзья: /friends"));
    }

    private void remove(long chatId, String name, boolean en) {
        boolean removed = !name.isEmpty() && bot.friendService.remove(chatId, name);
        sendMsg(chatId, removed ? (en ? "🗑 Removed." : "🗑 Удалено.")
            : (en ? "Format: <code>/unfriend Anna</code>. Names are in /friends."
                  : "Формат: <code>/unfriend Аня</code>. Имена — в /friends."));
    }

    private void friends(long chatId, User user, boolean en) {
        List<FriendService.Friend> list = bot.friendService.list(chatId);
        if (list.isEmpty()) {
            sendMsg(chatId, en ? "👥 No friends yet.\n\nAdd one: <code>/friend Anna, London</code>"
                               : "👥 Пока никого нет.\n\nДобавить: <code>/friend Аня, Лондон</code>");
            return;
        }
        StringBuilder out = new StringBuilder(en ? "👥 <b>Who is good to call</b>\n" : "👥 <b>Кому удобно позвонить</b>\n");
        for (FriendService.Friend f : list) {
            ZonedDateTime now = ZonedDateTime.now(ZoneId.of(f.zone()));
            int hour = now.getHour();
            boolean weekend = now.getDayOfWeek() == DayOfWeek.SATURDAY || now.getDayOfWeek() == DayOfWeek.SUNDAY;
            boolean work = hour >= 9 && hour < 18;
            boolean awake = hour >= 8 && hour < 22;
            String status = work && !weekend ? (en ? "🟢 working hours" : "🟢 рабочее время")
                : awake ? (weekend ? (en ? "🟡 day off" : "🟡 выходной") : (en ? "🟡 off work" : "🟡 нерабочее время"))
                : (en ? "🔴 probably asleep" : "🔴 скорее всего спит");
            out.append("\n<b>").append(Html.escape(f.name())).append("</b> · ").append(cityName(f.city(), en))
               .append("\n").append(time(now, user, en)).append("  ").append(status).append('\n');
        }
        out.append(en ? "\n/friend name, city — add\n/unfriend name — remove"
                      : "\n/friend имя, город — добавить\n/unfriend имя — удалить");
        sendMsg(chatId, out.toString());
    }

    private void invite(long chatId, String args, User user, boolean en) {
        String[] parts = args.split("\\s+", 2);
        if (!parts[0].matches("([01]?\\d|2[0-3]):[0-5]\\d")) {
            sendMsg(chatId, en ? "🔗 Format: <code>/invite 15:00</code> (your home time) or <code>/invite 15:00 London</code>"
                               : "🔗 Формат: <code>/invite 15:00</code> (по домашнему времени) или <code>/invite 15:00 Лондон</code>");
            return;
        }
        City city = parts.length > 1 ? cityService.findCity(parts[1].trim().toLowerCase()) : cityService.homeCity(user);
        if (city == null) {
            sendMsg(chatId, parts.length > 1 ? (en ? "❌ City not found." : "❌ Город не найден.")
                : (en ? "🏠 Set a home city first: /home London" : "🏠 Сначала задайте домашний город: /home Москва"));
            return;
        }
        ZoneId zone = ZoneId.of(city.getTimezone());
        String[] hm = parts[0].split(":");
        ZonedDateTime now = ZonedDateTime.now(zone);
        ZonedDateTime at = now.with(LocalTime.of(Integer.parseInt(hm[0]), Integer.parseInt(hm[1])));
        if (at.isBefore(now)) at = at.plusDays(1);
        String link = "https://t.me/" + bot.getBotUsername() + "?start=m_" + at.toEpochSecond();
        sendMsg(chatId, (en ? "🔗 <b>Meeting link</b>\n" : "🔗 <b>Ссылка на встречу</b>\n")
            + day(at, en) + ", " + time(at, user, en) + " · " + cityName(city.getName(), en)
            + "\n\n" + link + "\n\n"
            + (en ? "Forward it: everyone sees this moment in their own time."
                  : "Перешлите её: каждый увидит этот момент в своём времени."));
    }

    private void openInvite(long chatId, String code, User user, boolean en) {
        long now = System.currentTimeMillis() / 1000;
        long at = code.matches("\\d{9,11}") ? Long.parseLong(code) : 0;
        if (at < now - 31_536_000L || at > now + 63_072_000L) {
            sendMsg(chatId, en ? "❌ This link is broken or too old." : "❌ Ссылка повреждена или устарела.");
            return;
        }
        Instant moment = Instant.ofEpochSecond(at);
        StringBuilder out = new StringBuilder(en ? "📅 <b>You are invited to a meeting</b>\n\n" : "📅 <b>Вас приглашают на встречу</b>\n\n");
        City home = user == null ? null : cityService.homeCity(user);
        if (home != null) {
            ZonedDateTime t = moment.atZone(ZoneId.of(home.getTimezone()));
            out.append(en ? "Your time: <b>" : "По вашему времени: <b>").append(day(t, en)).append(", ")
               .append(time(t, user, en)).append("</b> (").append(cityName(home.getName(), en)).append(")");
        } else {
            for (String key : new String[]{"london", "moscow", "novosibirsk", "new york", "tokyo"}) {
                City c = cityService.findCity(key);
                if (c == null) continue;
                ZonedDateTime t = moment.atZone(ZoneId.of(c.getTimezone()));
                out.append(cityName(c.getName(), en)).append(": <b>").append(time(t, user, en)).append("</b>, ")
                   .append(day(t, en)).append('\n');
            }
            out.append(en ? "\n🏠 Set /home to see your own time." : "\n🏠 Задайте /home, чтобы видеть своё время.");
        }
        sendMsg(chatId, out.toString());
    }

    private void plan(long chatId, String args, boolean en) {
        List<City> cities = new ArrayList<>();
        for (String part : args.split(",")) {
            City c = part.isBlank() ? null : cityService.findCity(part.trim().toLowerCase());
            if (c != null) cities.add(c);
            else if (!part.isBlank()) {
                sendMsg(chatId, (en ? "❌ City not found: " : "❌ Город не найден: ") + Html.escape(part.trim()));
                return;
            }
        }
        if (cities.size() < 2 || cities.size() > 8) {
            sendMsg(chatId, en ? "🤝 From 2 to 8 cities, comma separated:\n<code>/plan London, Tokyo, New York</code>"
                               : "🤝 От 2 до 8 городов через запятую:\n<code>/plan Москва, Лондон, Токио</code>");
            return;
        }
        ZonedDateTime base = ZonedDateTime.now(ZoneId.of(cities.get(0).getTimezone())).plusHours(1).withMinute(0).withSecond(0).withNano(0);
        List<ZonedDateTime> hours = new ArrayList<>();
        for (int i = 0; i < 24; i++) hours.add(base.plusHours(i));
        // чем удобнее час для всех, тем выше; при равенстве — раньше
        hours.sort(Comparator.comparingInt((ZonedDateTime h) -> -score(h, cities)));
        StringBuilder out = new StringBuilder(en ? "🤝 <b>Best time to meet</b> (next 24 hours)\n" : "🤝 <b>Лучшее время для встречи</b> (ближайшие сутки)\n");
        for (ZonedDateTime h : hours.subList(0, 3).stream().sorted().toList()) {
            out.append('\n');
            for (City c : cities) {
                ZonedDateTime t = h.withZoneSameInstant(ZoneId.of(c.getTimezone()));
                int hour = t.getHour();
                out.append(hour >= 9 && hour < 18 ? "🟢 " : hour >= 7 && hour < 22 ? "🟡 " : "🔴 ")
                   .append(t.format(DateTimeFormatter.ofPattern("HH:mm"))).append("  ").append(cityName(c.getName(), en)).append('\n');
            }
        }
        out.append(en ? "\n🟢 working hours · 🟡 awake · 🔴 night" : "\n🟢 рабочее время · 🟡 не спят · 🔴 ночь");
        sendMsg(chatId, out.toString());
    }

    private static int score(ZonedDateTime moment, List<City> cities) {
        int total = 0;
        for (City c : cities) {
            int hour = moment.withZoneSameInstant(ZoneId.of(c.getTimezone())).getHour();
            total += hour >= 9 && hour < 18 ? 3 : hour >= 7 && hour < 22 ? 1 : -5;
        }
        return total;
    }

    private String cityName(String key, boolean en) {
        return Html.escape(bot.localCityName(key, en ? "en" : "ru"));
    }

    private static String time(ZonedDateTime t, User user, boolean en) {
        boolean half = user != null && "12".equals(user.getTimeFormat());
        return t.format(DateTimeFormatter.ofPattern(half ? "hh:mm a" : "HH:mm", Locale.ENGLISH));
    }

    private static String day(ZonedDateTime t, boolean en) {
        return t.format(DateTimeFormatter.ofPattern("d MMMM", en ? Locale.ENGLISH : new Locale("ru")));
    }
}
