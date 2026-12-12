package com.worldatlas.bot.controller;

import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.service.UserService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UserService userService;
    @PersistenceContext private EntityManager em;

    public AdminController(UserService userService) { this.userService = userService; }

    private User auth(String initData, String devChatId) {
        Long id = null;
        if (devChatId != null && !devChatId.isEmpty()) {
            try { id = Long.parseLong(devChatId); } catch (Exception ignored) {}
        }
        if (id == null && initData != null && !initData.isEmpty()) {
            int i = initData.indexOf("%22id%22%3A");
            if (i < 0) i = initData.indexOf("\"id\":");
            if (i >= 0) {
                int st = i + (initData.charAt(i) == '%' ? 11 : 5);
                int en = st;
                while (en < initData.length() && Character.isDigit(initData.charAt(en))) en++;
                if (en > st) try { id = Long.parseLong(initData.substring(st, en)); } catch (Exception ignored) {}
            }
        }
        return id == null ? null : userService.getUser(id);
    }

    private int rank(String r) {
        if ("OWNER".equals(r)) return 4;
        if ("ADMIN".equals(r)) return 3;
        if ("SUPPORT".equals(r)) return 2;
        if ("MODERATOR".equals(r)) return 1;
        return 0;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats(@RequestParam(required=false) String initData,
                                     @RequestParam(required=false) String devChatId) {
        Map<String, Object> out = new HashMap<>();
        User u = auth(initData, devChatId);
        if (u == null || rank(u.getRole().name()) < 1) { out.put("ok", false); return out; }
        Long total = em.createQuery("SELECT COUNT(x) FROM User x", Long.class).getSingleResult();
        Long withHome = em.createQuery("SELECT COUNT(x) FROM User x WHERE x.homeCity IS NOT NULL AND x.homeCity <> ''", Long.class).getSingleResult();
        Long banned = em.createQuery("SELECT COUNT(x) FROM User x WHERE x.banned = true", Long.class).getSingleResult();
        out.put("ok", true);
        out.put("total", total);
        out.put("withHome", withHome);
        out.put("banned", banned);
        out.put("role", u.getRole().name());
        return out;
    }

    @GetMapping("/users")
    public Map<String, Object> users(@RequestParam(required=false) String initData,
                                     @RequestParam(required=false) String devChatId) {
        Map<String, Object> out = new HashMap<>();
        User u = auth(initData, devChatId);
        if (u == null || rank(u.getRole().name()) < 3) { out.put("ok", false); return out; }
        List<User> list = em.createQuery("SELECT x FROM User x ORDER BY x.chatId DESC", User.class).setMaxResults(50).getResultList();
        List<Map<String, Object>> arr = new ArrayList<>();
        for (User x : list) {
            Map<String, Object> m = new HashMap<>();
            m.put("chatId", x.getChatId());
            m.put("username", x.getUsername());
            m.put("firstName", x.getFirstName());
            m.put("role", x.getRole().name());
            m.put("lang", x.getLanguage());
            m.put("banned", x.isBanned());
            arr.add(m);
        }
        out.put("ok", true);
        out.put("users", arr);
        return out;
    }

    @GetMapping("/support")
    public Map<String, Object> support(@RequestParam(required=false) String initData,
                                       @RequestParam(required=false) String devChatId) {
        Map<String, Object> out = new HashMap<>();
        User u = auth(initData, devChatId);
        if (u == null || rank(u.getRole().name()) < 2) { out.put("ok", false); return out; }
        List<?> list = em.createQuery("SELECT m FROM SupportMessage m ORDER BY m.createdAt DESC").setMaxResults(30).getResultList();
        List<Map<String, Object>> arr = new ArrayList<>();
        for (Object o : list) {
            com.worldatlas.bot.entity.SupportMessage m = (com.worldatlas.bot.entity.SupportMessage) o;
            Map<String, Object> mm = new HashMap<>();
            mm.put("id", m.getId());
            mm.put("text", m.getText());
            mm.put("answered", m.isAnswered());
            mm.put("date", String.valueOf(m.getCreatedAt()));
            arr.add(mm);
        }
        out.put("ok", true);
        out.put("messages", arr);
        return out;
    }
}
