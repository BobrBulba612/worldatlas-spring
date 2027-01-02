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

    @org.springframework.beans.factory.annotation.Autowired
    private com.worldatlas.bot.service.TelegramAuth telegramAuth;

    @org.springframework.beans.factory.annotation.Autowired
    private com.worldatlas.bot.service.DesktopAuth desktopAuth;

    private User auth(String initData, String devChatId) {
        com.worldatlas.bot.service.TelegramAuth.Profile who = desktopAuth.profile(initData);
        Long id = who == null ? null : who.id();
        User u = id == null ? null : userService.getUser(id);
        return u == null || u.isBanned() ? null : u;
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
        out.put("unanswered", supportService.getUnanswered().size());
        return out;
    }

    @GetMapping("/users")
    public Map<String, Object> users(@RequestParam(required=false) String initData,
                                     @RequestParam(required=false) String devChatId,
                                     @RequestParam(defaultValue="") String q) {
        Map<String, Object> out = new HashMap<>();
        User u = auth(initData, devChatId);
        if (u == null || rank(u.getRole().name()) < 3) { out.put("ok", false); return out; }
        String find = q.trim().replace("@", "").toLowerCase();
        List<User> list = find.isEmpty()
            ? em.createQuery("SELECT x FROM User x ORDER BY x.chatId DESC", User.class).setMaxResults(100).getResultList()
            : em.createQuery("SELECT x FROM User x WHERE LOWER(x.username) LIKE :q OR LOWER(x.firstName) LIKE :q "
                    + "OR CAST(x.chatId AS string) LIKE :q ORDER BY x.chatId DESC", User.class)
                .setParameter("q", "%" + find + "%").setMaxResults(100).getResultList();
        List<Map<String, Object>> arr = new ArrayList<>();
        com.worldatlas.bot.service.TelegramNames.prefetch(list.stream().map(User::getChatId).toList());
        for (User x : list) {
            Map<String, Object> m = new HashMap<>();
            m.put("chatId", x.getChatId());
            m.put("username", com.worldatlas.bot.service.TelegramNames.username(x.getChatId(), x));
            m.put("firstName", com.worldatlas.bot.service.TelegramNames.firstName(x.getChatId(), x)
                + (UserService.isApp(x.getChatId()) ? " (app)" : ""));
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
            User author = userService.getUser(m.getChatId());
            mm.put("chatId", m.getChatId());
            mm.put("username", author != null ? author.getUsername() : null);
            mm.put("firstName", author != null ? author.getFirstName() : null);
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
        if (UserService.isApp(target)) { out.put("ok", false); out.put("error", "app_account"); return out; }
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

    @org.springframework.beans.factory.annotation.Autowired
    private com.worldatlas.bot.service.SupportService supportService;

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
        supportService.answerMessage(mid, text.trim());
        try {
            com.worldatlas.bot.bot.WorldAtlasBot bot = com.worldatlas.bot.config.BotConfig.getBot();
            if (bot != null) {
                org.telegram.telegrambots.meta.api.methods.send.SendMessage sm =
                    new org.telegram.telegrambots.meta.api.methods.send.SendMessage();
                sm.setChatId(String.valueOf(m.getChatId()));
                User target = userService.getUser(m.getChatId());
                sm.setText(com.worldatlas.bot.service.SupportService.replyNote(
                    target != null && "en".equals(target.getLanguage()),
                    com.worldatlas.bot.service.SupportService.preview(m.getText()), text.trim()));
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
