package com.worldatlas.bot.service;

import com.worldatlas.bot.entity.ChatMessage;
import com.worldatlas.bot.entity.CustomCity;
import com.worldatlas.bot.entity.Digest;
import com.worldatlas.bot.entity.Reminder;
import com.worldatlas.bot.entity.SupportMessage;
import com.worldatlas.bot.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;

/**
 * Всё, что хранится о человеке: выгрузка и удаление.
 * Добавляете таблицу с данными людей — допишите её в оба метода.
 */
@Service
public class UserDataService {

    @PersistenceContext
    private EntityManager em;

    /**
     * Удаляет данные человека. У заблокированного остаётся только отметка о блокировке,
     * у сотрудника — только роль, чтобы удаление не снимало бан и не отбирало доступ.
     */
    @Transactional
    public void delete(Long chatId) {
        bulk("delete from CommandUsage x where x.chatId = :id", chatId);
        bulk("delete from Reminder x where x.chatId = :id", chatId);
        bulk("delete from CustomCity x where x.userId = :id", chatId);
        bulk("delete from SupportMessage x where x.chatId = :id", chatId);
        bulk("delete from ChatMessage x where x.chatId = :id", chatId);
        bulk("delete from UserState x where x.chatId = :id", chatId);
        bulk("delete from Digest x where x.chatId = :id", chatId);

        em.createNativeQuery("delete from app_passwords where chat_id = :id").setParameter("id", chatId).executeUpdate();
        em.createNativeQuery("delete from desktop_sessions where chat_id = :id").setParameter("id", chatId).executeUpdate();
        em.createNativeQuery("delete from user_prefs where chat_id = :id").setParameter("id", chatId).executeUpdate();
        em.createNativeQuery("delete from friends where owner_id = :id").setParameter("id", chatId).executeUpdate();

        User user = em.find(User.class, chatId);
        if (user == null) return;
        boolean staff = user.getRole() != null && user.getRole() != User.Role.USER;
        if (!user.isBanned() && (!staff || UserService.isApp(chatId))) {
            em.remove(user);
            return;
        }
        if (user.getFavorites() == null) user.setFavorites(new HashSet<>());
        user.getFavorites().clear();
        user.setUsername(null);
        user.setFirstName(null);
        user.setLastName(null);
        user.setHomeCity(null);
        user.setHomeTimezone(null);
        user.setHomeLat(null);
        user.setHomeLon(null);
        user.setTermsVersion(null);
        user.setSimpleMode(null);
        user.setLanguage("ru");
        user.setTimeFormat("24");
        user.setSubscribed(false);
        if (!staff) user.setRole(User.Role.USER);
    }

    private void bulk(String jpql, Long chatId) {
        em.createQuery(jpql).setParameter("id", chatId).executeUpdate();
    }

    private <T> List<T> rows(String jpql, Class<T> type, Long chatId) {
        return em.createQuery(jpql, type).setParameter("id", chatId).getResultList();
    }

    /** Всё о человеке обычным текстом. */
    @Transactional(readOnly = true)
    public String export(Long chatId, boolean en) {
        StringBuilder out = new StringBuilder(en ? "WorldTimeMap: your data\n" : "WorldTimeMap: ваши данные\n");
        User u = em.find(User.class, chatId);
        line(out, "ID", chatId);
        if (u != null) {
            line(out, en ? "First name" : "Имя", u.getFirstName());
            line(out, en ? "Last name" : "Фамилия", u.getLastName());
            line(out, en ? "Username" : "Ник", u.getUsername());
            line(out, en ? "Language" : "Язык", u.getLanguage());
            line(out, en ? "Time format" : "Формат времени", u.getTimeFormat());
            line(out, en ? "Home city" : "Домашний город", u.getHomeCity());
            line(out, en ? "Home time zone" : "Часовой пояс дома", u.getHomeTimezone());
            line(out, en ? "Home point on the map" : "Точка дома на карте",
                u.getHomeLat() == null || u.getHomeLon() == null ? null : u.getHomeLat() + ", " + u.getHomeLon());
            line(out, en ? "Favorites" : "Избранное",
                u.getFavorites() == null ? null : String.join(", ", u.getFavorites()));
            line(out, en ? "Compare with home" : "Сравнение с домом", u.isShowHomeComparison());
            line(out, en ? "Weather" : "Погода", u.getShowWeather());
            line(out, en ? "Sunrise and sunset" : "Восход и закат", u.getShowSunriseSunset());
            line(out, en ? "Photos" : "Фото", u.getShowLandmark());
            line(out, en ? "Simple mode" : "Простой режим", u.getSimpleMode());
            line(out, en ? "Role" : "Роль", u.getRole());
            line(out, en ? "Banned" : "Блокировка", u.isBanned());
            line(out, en ? "Accepted terms version" : "Принятая версия соглашения", u.getTermsVersion());
        }
        Digest digest = em.find(Digest.class, chatId);
        if (digest != null) {
            line(out, en ? "Morning summary" : "Утренняя сводка", digest.getSendAt() + " " + digest.getZone());
        }

        out.append(en ? "\n\nCustom cities:" : "\n\nСвои города:");
        for (CustomCity c : rows("select x from CustomCity x where x.userId = :id order by x.id", CustomCity.class, chatId)) {
            out.append("\n- ").append(c.getName()).append(", ").append(c.getTimezone());
        }
        out.append(en ? "\n\nFriends:" : "\n\nДрузья:");
        for (Object row : em.createNativeQuery("select name, city from friends where owner_id = :id order by id")
                .setParameter("id", chatId).getResultList()) {
            Object[] friend = (Object[]) row;
            out.append("\n- ").append(friend[0]).append(", ").append(friend[1]);
        }
        line(out, en ? "Desktop app sign-ins" : "Входы из приложения на компьютере", em.createNativeQuery(
            "select count(*) from desktop_sessions where chat_id = :id").setParameter("id", chatId).getSingleResult());
        out.append(en ? "\n\nReminders:" : "\n\nНапоминания:");
        for (Reminder r : rows("select x from Reminder x where x.chatId = :id order by x.id", Reminder.class, chatId)) {
            out.append("\n- ").append(r.getCityName()).append(", ").append(r.getTime()).append(", ")
               .append(r.getDays()).append(": ").append(r.getText() == null ? "" : r.getText());
        }
        out.append(en ? "\n\nSupport chat:" : "\n\nЧат поддержки:");
        for (ChatMessage m : rows("select x from ChatMessage x where x.chatId = :id order by x.id", ChatMessage.class, chatId)) {
            out.append("\n- ").append(m.getCreatedAt()).append(m.isStaff() ? (en ? " support: " : " поддержка: ") : (en ? " you: " : " вы: "))
               .append(m.getText() == null ? "" : m.getText());
            if (m.getPhotoId() != null) out.append(en ? " [image]" : " [картинка]");
        }
        out.append(en ? "\n\nSupport requests:" : "\n\nОбращения в поддержку:");
        for (SupportMessage m : rows("select x from SupportMessage x where x.chatId = :id order by x.id", SupportMessage.class, chatId)) {
            out.append("\n- ").append(m.getCreatedAt()).append(": ").append(m.getText());
            if (m.getAdminReply() != null) out.append(en ? "\n  reply: " : "\n  ответ: ").append(m.getAdminReply());
        }
        out.append(en ? "\n\nCommand statistics:" : "\n\nСтатистика команд:");
        for (Object[] row : rows("select x.command, count(x) from CommandUsage x where x.chatId = :id group by x.command order by x.command",
                Object[].class, chatId)) {
            out.append("\n- ").append(row[0]).append(": ").append(row[1]);
        }
        return out.append('\n').toString();
    }

    private static void line(StringBuilder out, String name, Object value) {
        out.append('\n').append(name).append(": ").append(value == null ? "-" : value);
    }
}
