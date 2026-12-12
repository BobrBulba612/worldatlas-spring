package com.worldatlas.bot.controller;

import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.service.UserService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@RestController
@RequestMapping("/api/admin")
@Transactional
public class AdminController {

    private final UserService userService;
    private final com.worldatlas.bot.service.VisitService visitService;
    @PersistenceContext private EntityManager em;

    public AdminController(UserService userService, com.worldatlas.bot.service.VisitService visitService) {
        this.userService = userService; this.visitService = visitService;
    }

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

    @GetMapping("/roles")
    public Map<String, Object> roles(@RequestParam(required=false) String initData,
                                     @RequestParam(required=false) String devChatId) {
        Map<String, Object> out = new HashMap<>();
        User u = auth(initData, devChatId);
        if (u == null || rank(u.getRole().name()) < 3) { out.put("ok", false); return out; }
        List<String> rs = new ArrayList<>();
        for (User.Role r : User.Role.values()) rs.add(r.name());
        out.put("ok", true);
        out.put("roles", rs);
        out.put("myRank", rank(u.getRole().name()));
        return out;
    }

    @PostMapping("/role")
    public Map<String, Object> setRole(@RequestBody Map<String, Object> b) {
        Map<String, Object> out = new HashMap<>();
        User me = auth((String) b.get("initData"), (String) b.get("devChatId"));
        if (me == null || rank(me.getRole().name()) < 3) { out.put("ok", false); return out; }
        Object ido = b.get("chatId");
        Long target = ido instanceof Number ? ((Number) ido).longValue() : null;
        if (target == null) { out.put("ok", false); return out; }
        User t = userService.getUser(target);
        if (t == null) { out.put("ok", false); return out; }
        if (rank(t.getRole().name()) >= rank(me.getRole().name()) && !target.equals(me.getChatId())) {
            out.put("ok", false); out.put("error", "rank_too_high"); return out;
        }
        try {
            User.Role nr = User.Role.valueOf(String.valueOf(b.get("role")));
            if (rank(nr.name()) >= rank(me.getRole().name())) { out.put("ok", false); out.put("error", "cannot_grant"); return out; }
            userService.setRole(target, nr);
            out.put("ok", true); out.put("role", nr.name());
        } catch (Exception e) { out.put("ok", false); out.put("error", "bad_role"); }
        return out;
    }

    @PostMapping("/ban")
    public Map<String, Object> ban(@RequestBody Map<String, Object> b) {
        Map<String, Object> out = new HashMap<>();
        User me = auth((String) b.get("initData"), (String) b.get("devChatId"));
        if (me == null || rank(me.getRole().name()) < 3) { out.put("ok", false); return out; }
        Object ido = b.get("chatId");
        Long target = ido instanceof Number ? ((Number) ido).longValue() : null;
        if (target == null) { out.put("ok", false); return out; }
        User t = userService.getUser(target);
        if (t == null) { out.put("ok", false); return out; }
        if (rank(t.getRole().name()) >= rank(me.getRole().name())) { out.put("ok", false); out.put("error", "rank_too_high"); return out; }
        boolean v = Boolean.TRUE.equals(b.get("banned"));
        userService.setBanned(target, v);
        out.put("ok", true); out.put("banned", v);
        return out;
    }

    @PostMapping("/support/reply")
    public Map<String, Object> reply(@RequestBody Map<String, Object> b) {
        Map<String, Object> out = new HashMap<>();
        User me = auth((String) b.get("initData"), (String) b.get("devChatId"));
        if (me == null || rank(me.getRole().name()) < 2) { out.put("ok", false); return out; }
        Object ido = b.get("id");
        Long mid = ido instanceof Number ? ((Number) ido).longValue() : null;
        String text = String.valueOf(b.get("text"));
        if (mid == null || text.trim().isEmpty()) { out.put("ok", false); return out; }
        com.worldatlas.bot.entity.SupportMessage m =
            em.find(com.worldatlas.bot.entity.SupportMessage.class, mid);
        if (m == null) { out.put("ok", false); return out; }
        m.setAdminReply(text.trim());
        m.setAnswered(true);
        em.merge(m);
        try {
            com.worldatlas.bot.bot.WorldAtlasBot bot = com.worldatlas.bot.config.BotConfig.getBot();
            if (bot != null) {
                org.telegram.telegrambots.meta.api.methods.send.SendMessage sm =
                    new org.telegram.telegrambots.meta.api.methods.send.SendMessage();
                sm.setChatId(String.valueOf(m.getChatId()));
                sm.setText("\ud83d\udcac \u041e\u0442\u0432\u0435\u0442 \u043f\u043e\u0434\u0434\u0435\u0440\u0436\u043a\u0438:\n\n" + text.trim());
                bot.execute(sm);
            }
        } catch (Exception ignored) {}
        out.put("ok", true);
        return out;
    }

    @GetMapping("/stats/daily")
    public Map<String, Object> daily(@RequestParam(required=false) String initData,
                                     @RequestParam(required=false) String devChatId,
                                     @RequestParam(defaultValue="60") int days) {
        Map<String, Object> out = new HashMap<>();
        User u = auth(initData, devChatId);
        if (u == null || rank(u.getRole().name()) < 1) { out.put("ok", false); return out; }
        out.put("ok", true);
        out.put("series", visitService.series(days));
        return out;
    }
}
