package com.worldatlas.bot.bot;

import com.worldatlas.bot.entity.City;
import com.worldatlas.bot.entity.SupportMessage;
import com.worldatlas.bot.entity.User;

import java.util.List;

/** Домашний город, мировые часы, конвертер, разница во времени и статистика. */
class CityTimeCommands extends BotModule {

    CityTimeCommands(WorldAtlasBot bot) {
        super(bot);
    }

    boolean handleCommand(long chatId, String text, User user, String lang) {
        if (text.equals("/home")) {
            logCommandUsage("/home", chatId);
            String homeCity = userService.getHomeCity(chatId);
            if (homeCity != null) {
                City city = cityService.homeCity(user);
                if (city != null) {
                    String displayName = cityService.getCityNameLocalized(city, lang);
                    String countryName = cityService.getCountryLocalized(city, lang);
                    java.time.ZonedDateTime cityTime = java.time.ZonedDateTime.now(java.time.ZoneId.of(city.getTimezone()));
                    String timePattern = "12".equals(user.getTimeFormat()) ? "hh:mm a" : "HH:mm";
                    String timeStr = cityTime.format(java.time.format.DateTimeFormatter.ofPattern(timePattern, "en".equals(lang) ? java.util.Locale.ENGLISH : new java.util.Locale("ru")));
                    String utcStr = utc(cityTime);

                    StringBuilder sb = new StringBuilder();
                    sb.append("🏠 <b>").append("en".equals(lang) ? "Your Home City" : "Ваш домашний город").append("</b>\n\n");
                    sb.append("🌍 <b>").append(displayName).append("</b>\n");
                    if (countryName != null && !countryName.isEmpty()) sb.append("   📍 ").append(countryName).append("\n");
                    sb.append("   🕐 ").append(timeStr).append(" | 🌐 ").append(utcStr).append("\n\n");
                    sb.append("en".equals(lang) ? "Use /home city to change it." : "Используйте /home город чтобы изменить.");
                    sendMsg(chatId, sb.toString());
                }
            } else {
                sendMsg(chatId, "en".equals(lang) ?
                    "🏠 You haven't set a home city yet.\n\nUse /home Moscow, or send a location (📎 → Location)." :
                    "🏠 Вы еще не задали домашний город.\n\nИспользуйте /home Москва или отправьте геопозицию (📎 → Геопозиция).");
            }
            return true;
        }

        // МИРОВЫЕ ЧАСЫ
        if (text.equals("/worldclock")) {
            logCommandUsage("/worldclock", chatId);
            String[] worldCities = {"los angeles", "new york", "london", "moscow", "dubai", "beijing", "tokyo", "sydney"};

            StringBuilder sb = new StringBuilder();
            sb.append("🌍 <b>").append("en".equals(lang) ? "World Clock" : "Мировые часы").append("</b>\n\n");

            for (String cityName : worldCities) {
                City city = cityService.findCity(cityName);
                if (city != null) {
                    java.time.ZonedDateTime cityTime = java.time.ZonedDateTime.now(java.time.ZoneId.of(city.getTimezone()));
                    String timePattern = "12".equals(user.getTimeFormat()) ? "hh:mm a" : "HH:mm";
                    String timeStr = cityTime.format(java.time.format.DateTimeFormatter.ofPattern(timePattern, "en".equals(lang) ? java.util.Locale.ENGLISH : new java.util.Locale("ru")));
                    String displayName = cityService.getCityNameLocalized(city, lang);

                    String utcStr = utc(cityTime);

                    int hour = cityTime.getHour();
                    sb.append(hour >= 7 && hour < 19 ? "☀️ " : "🌙 ").append("<b>").append(timeStr).append("</b>  ")
                      .append(displayName).append("  <i>").append(utcStr).append("</i>\n");
                }
            }

            sendMsg(chatId, sb.toString());
            return true;
        }

        // КОНВЕРТЕР ВРЕМЕНИ
        if (text.startsWith("/convert ")) {
            String homeCity = userService.getHomeCity(chatId);
            if (homeCity == null) {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ You haven't set a home city. Use /home city to set it." :
                    "❌ Вы не задали домашний город. Используйте /home город чтобы задать.");
                return true;
            }

            City city1 = cityService.homeCity(user);
            if (city1 == null) {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ Home city not found in database." :
                    "❌ Домашний город не найден в базе данных.");
                return true;
            }

            String args = text.substring("/convert ".length()).trim();
            String[] parts = args.split("\\s+");

            if (parts.length < 2) {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ Format: /convert Tokyo 15:00" :
                    "❌ Формат: /convert Токио 15:00");
                return true;
            }

            // Последний элемент - время
            String timeStr = parts[parts.length - 1];
            if (!timeStr.matches("([01]?\\d|2[0-3]):[0-5]\\d")) {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ Invalid time format. Use HH:MM (e.g., 15:00)." :
                    "❌ Неверный формат времени. Используйте ЧЧ:ММ (например, 15:00).");
                return true;
            }

            // Собираем строку города (все кроме последнего элемента)
            StringBuilder cityBuilder = new StringBuilder();
            for (int i = 0; i < parts.length - 1; i++) {
                if (i > 0) cityBuilder.append(" ");
                cityBuilder.append(parts[i]);
            }
            String cityStr = cityBuilder.toString().toLowerCase().trim();

            City city2 = cityService.findCity(cityStr);
            if (city2 == null) {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ City not found." :
                    "❌ Город не найден.");
                return true;
            }

            // Конвертируем время
            java.time.ZoneId zone1 = java.time.ZoneId.of(city1.getTimezone());
            java.time.ZoneId zone2 = java.time.ZoneId.of(city2.getTimezone());

            String[] timeParts = timeStr.split(":");
            int hours = Integer.parseInt(timeParts[0]);
            int minutes = Integer.parseInt(timeParts[1]);

            java.time.ZonedDateTime timeInCity1 = java.time.ZonedDateTime.of(java.time.LocalDate.now(zone1), java.time.LocalTime.of(hours, minutes), zone1);
            java.time.ZonedDateTime timeInCity2 = timeInCity1.withZoneSameInstant(zone2);

            String timePattern = "12".equals(user.getTimeFormat()) ? "hh:mm a" : "HH:mm";
            String convertedTimeStr = timeInCity2.format(java.time.format.DateTimeFormatter.ofPattern(timePattern, "en".equals(lang) ? java.util.Locale.ENGLISH : new java.util.Locale("ru")));

            String displayName1 = cityService.getCityNameLocalized(city1, lang);
            String displayName2 = cityService.getCityNameLocalized(city2, lang);

            long days = java.time.temporal.ChronoUnit.DAYS.between(timeInCity1.toLocalDate(), timeInCity2.toLocalDate());
            boolean en = "en".equals(lang);
            String dayNote = days > 0 ? (en ? " (next day)" : " (следующий день)") : days < 0 ? (en ? " (previous day)" : " (предыдущий день)") : "";
            sendMsg(chatId, (en ? "🔄 <b>Time converter</b>\n\n" : "🔄 <b>Конвертер времени</b>\n\n")
                + "<b>" + timeInCity1.format(java.time.format.DateTimeFormatter.ofPattern(timePattern, java.util.Locale.ENGLISH)) + "</b>  " + displayName1 + "\n"
                + "<b>" + convertedTimeStr + "</b>  " + displayName2 + dayNote);
            return true;
        }

        // РАЗНИЦА ВО ВРЕМЕНИ
        if (text.startsWith("/diff ")) {
            String args = text.substring("/diff ".length()).trim().toLowerCase();

            City city1 = null;
            City city2 = null;

            // делим только по пробелам: «нью-йорк лондон», «new york london»
            for (int i = args.indexOf(' '); i > 0; i = args.indexOf(' ', i + 1)) {
                String part1 = args.substring(0, i).trim();
                String part2 = args.substring(i).trim();
                City c1 = cityService.findCity(part1);
                if (c1 != null) {
                    City c2 = cityService.findCity(part2);
                    if (c2 != null) {
                        city1 = c1;
                        city2 = c2;
                        break;
                    }
                }
            }

            if (city1 == null || city2 == null) {
                sendMsg(chatId, "en".equals(lang) ?
                    "❌ Cities not found. Format: /diff Moscow New York" :
                    "❌ Города не найдены. Формат: /diff Москва Нью-Йорк");
                return true;
            }

            java.time.ZoneId zone1 = java.time.ZoneId.of(city1.getTimezone());
            java.time.ZoneId zone2 = java.time.ZoneId.of(city2.getTimezone());

            java.time.ZonedDateTime now1 = java.time.ZonedDateTime.now(zone1);
            int offset1 = zone1.getRules().getOffset(now1.toInstant()).getTotalSeconds();
            int offset2 = zone2.getRules().getOffset(now1.toInstant()).getTotalSeconds();
            double diffHours = (offset2 - offset1) / 3600.0;

            String displayName1 = cityService.getCityNameLocalized(city1, lang);
            String displayName2 = cityService.getCityNameLocalized(city2, lang);

            String diffStr = (diffHours >= 0 ? "+" : "") + java.math.BigDecimal.valueOf(diffHours).stripTrailingZeros().toPlainString();

            boolean en = "en".equals(lang);
            java.time.format.DateTimeFormatter clock = java.time.format.DateTimeFormatter.ofPattern(
                "12".equals(user.getTimeFormat()) ? "hh:mm a" : "HH:mm", java.util.Locale.ENGLISH);
            sendMsg(chatId, (en ? "🕐 <b>Time difference</b>\n\n" : "🕐 <b>Разница во времени</b>\n\n")
                + "<b>" + now1.format(clock) + "</b>  " + displayName1 + "\n"
                + "<b>" + now1.withZoneSameInstant(zone2).format(clock) + "</b>  " + displayName2 + "\n\n"
                + (en ? "Difference: <b>" + diffStr + " h</b>" : "Разница: <b>" + diffStr + " ч</b>"));
            return true;
        }

        return false;
    }

    boolean handleStats(long chatId, String text, User user, String lang) {
        boolean isStaff = user.getRole() == User.Role.ADMIN || user.getRole() == User.Role.OWNER
            || chatId == com.worldatlas.bot.service.UserService.MAIN_ADMIN_ID;
        if (text.equals("/mystats") || (text.equals("/stats") && !isStaff)) {
            try {
                int favCount = userService.getFavorites(chatId).size();
                int customCount = customCityService.getUserCustomCities(chatId).size();
                int reminderCount = reminderService.list(chatId).size();
                List<SupportMessage> tickets = supportService.getUserMessages(chatId);

                String body = "en".equals(lang) ?
                    "📊 <b>Your statistics</b>\n\n" +
                    "⭐ Favorite cities: <b>" + favCount + "</b>\n" +
                    "🏙️ Custom cities: <b>" + customCount + "</b>\n" +
                    "⏰ Active reminders: <b>" + reminderCount + "</b>\n" +
                    "💬 Support tickets: <b>" + tickets.size() + "</b>\n" +
                    "🌐 Language: <b>" + ("en".equals(user.getLanguage()) ? "English" : "Русский") + "</b>\n" +
                    "🕐 Time format: <b>" + user.getTimeFormat() + "-hour</b>\n" +
                    (user.getHomeCity() != null ? "🏠 Home city: <b>" + bot.localCityName(user.getHomeCity(), "en") + "</b>" : "") :
                    "📊 <b>Ваша статистика</b>\n\n" +
                    "⭐ Избранных городов: <b>" + favCount + "</b>\n" +
                    "🏙️ Своих городов: <b>" + customCount + "</b>\n" +
                    "⏰ Активных напоминаний: <b>" + reminderCount + "</b>\n" +
                    "💬 Обращений в поддержку: <b>" + tickets.size() + "</b>\n" +
                    "🌐 Язык: <b>" + ("en".equals(user.getLanguage()) ? "English" : "Русский") + "</b>\n" +
                    "🕐 Формат времени: <b>" + user.getTimeFormat() + "-часовой</b>\n" +
                    (user.getHomeCity() != null ? "🏠 Домашний город: <b>" + bot.localCityName(user.getHomeCity(), "ru") + "</b>" : "");

                sendMsg(chatId, body);
            } catch (Exception e) {
                sendMsg(chatId, "❌ " + e.getMessage());
            }
            return true;
        }
        return false;
    }

    private static String utc(java.time.ZonedDateTime time) {
        return "UTC" + (time.getOffset().getTotalSeconds() == 0 ? "+00:00" : time.getOffset().getId());
    }
}
