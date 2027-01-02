package com.worldatlas.bot.controller;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.worldatlas.bot.bot.WorldAtlasBot;
import com.worldatlas.bot.config.BotConfig;
import com.worldatlas.bot.entity.ChatMessage;
import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.repository.ChatMessageRepository;
import com.worldatlas.bot.repository.UserRepository;
import com.worldatlas.bot.service.SupportService;
import com.worldatlas.bot.service.TelegramAuth;
import com.worldatlas.bot.service.UserService;
import org.springframework.web.bind.annotation.*;
import org.telegram.telegrambots.meta.api.methods.GetFile;
import org.telegram.telegrambots.meta.api.methods.GetUserProfilePhotos;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendPhoto;
import org.telegram.telegrambots.meta.api.objects.InputFile;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.UserProfilePhotos;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Чат поддержки мини-приложения. Обычный пользователь видит только свой диалог. */
@RestController
@RequestMapping("/api/chat")
public class ChatController {
    private static final int PER_MINUTE = 2;
    private static final int MAX_TEXT = 1000;
    private static final int MAX_IMAGE_BASE64 = 4_000_000;
    private static final int MAX_IMAGES = 2;

    private final TelegramAuth auth;
    private final UserService userService;
    private final UserRepository users;
    private final ChatMessageRepository messages;
    private final SupportService support;
    private final Map<Long, Deque<Long>> recent = new ConcurrentHashMap<>();
    private final Cache<Long, String> avatars = Caffeine.newBuilder()
        .maximumSize(500).expireAfterWrite(Duration.ofMinutes(30)).build();

    public ChatController(TelegramAuth auth, UserService userService,
                          UserRepository users, ChatMessageRepository messages,
                          SupportService support) {
        this.auth = auth;
        this.userService = userService;
        this.users = users;
        this.messages = messages;
        this.support = support;
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.worldatlas.bot.service.DesktopAuth desktopAuth;

    private User me(Map<String, Object> body) {
        String initData = (String) body.get("initData");
        TelegramAuth.Profile p = desktopAuth.profile(initData);
        if (p == null || userService.getUser(p.id()) == null) return null;
        // заодно обновляем имя и ник, если они изменились
        User user = userService.findOrCreate(p.id(), p.username(), p.firstName(), p.lastName());
        // заблокированный сотрудник не должен пользоваться чатом поддержки
        return user.isBanned() && isStaff(user) ? null : user;
    }

    private static final String APPEAL = "⚠️ Обжалование блокировки:\n";
    private static final int APPEAL_MIN = 30;

    /** Заблокированный может писать раз в час; здесь он же видит ответ на последнее обращение. */
    @PostMapping("/appeal")
    public synchronized Map<String, Object> appeal(@RequestBody Map<String, Object> body) {
        TelegramAuth.Profile p = desktopAuth.profile((String) body.get("initData"));
        User me = p == null ? null : userService.getUser(p.id());
        if (me == null || !me.isBanned()) return fail("unauthorized");
        ChatMessage last = messages.findTopByChatIdAndStaffFalseOrderByIdDesc(me.getChatId());
        if (last != null && (last.getText() == null || !last.getText().startsWith(APPEAL))) last = null;
        long wait = last == null ? 0 : Math.max(0,
            Duration.ofHours(1).minus(Duration.between(last.getCreatedAt(), java.time.Instant.now())).toSeconds());

        String text = body.get("text") instanceof String t ? t.trim() : "";
        if (!text.isEmpty()) {
            if (wait > 0) return Map.of("ok", false, "error", "too_fast", "wait", wait);
            if (text.length() < APPEAL_MIN) return fail("too_short");
            if (text.length() > MAX_TEXT - APPEAL.length()) return fail("too_long");
            notifyStaff(me.getChatId(), APPEAL + text, null);
            messages.save(new ChatMessage(me.getChatId(), false, APPEAL + text, null));
            return Map.of("ok", true, "wait", 3600, "reply", "", "sent", true);
        }
        String reply = "";
        if (last != null) {
            for (ChatMessage m : messages.findTop100ByChatIdAndIdGreaterThanOrderByIdDesc(me.getChatId(), last.getId())) {
                if (m.isStaff() && m.getText() != null && !m.getText().isEmpty()) { reply = m.getText(); break; }
            }
        }
        return Map.of("ok", true, "wait", wait, "reply", reply, "sent", last != null);
    }

    private static boolean isStaff(User u) {
        return u.getRole() == User.Role.OWNER || u.getRole() == User.Role.SUPPORT
            || UserService.MAIN_ADMIN_ID.equals(u.getChatId());
    }

    private static Long number(Object value) {
        return value instanceof Number n ? n.longValue() : null;
    }

    private static Map<String, Object> fail(String error) {
        return Map.of("ok", false, "error", error);
    }

    private static Map<String, Object> json(ChatMessage m) {
        Map<String, Object> out = new HashMap<>();
        out.put("id", m.getId());
        out.put("staff", m.isStaff());
        out.put("text", m.getText() == null ? "" : m.getText());
        out.put("image", m.getPhotoId() != null);
        out.put("quote", m.getQuote() == null ? "" : m.getQuote());
        out.put("time", m.getCreatedAt().toEpochMilli());
        return out;
    }

    private String nameOf(Long chatId) {
        return com.worldatlas.bot.service.TelegramNames.label(chatId, userService.getUser(chatId));
    }

    /** Список всех диалогов — только для owner и support. */
    @PostMapping("/list")
    public Map<String, Object> list(@RequestBody Map<String, Object> body) {
        User me = me(body);
        if (me == null) return fail("unauthorized");
        if (!isStaff(me)) return Map.of("ok", true, "staff", false);
        List<Map<String, Object>> chats = new ArrayList<>();
        List<ChatMessage> last = messages.findLastOfEachChat();
        com.worldatlas.bot.service.TelegramNames.prefetch(last.stream().limit(100).map(ChatMessage::getChatId).toList());
        for (ChatMessage m : last) {
            if (chats.size() >= 100) break;
            Map<String, Object> chat = json(m);
            chat.put("chatId", m.getChatId());
            chat.put("name", nameOf(m.getChatId()));
            chats.add(chat);
        }
        return Map.of("ok", true, "staff", true, "chats", chats);
    }

    @PostMapping("/messages")
    public Map<String, Object> messages(@RequestBody Map<String, Object> body) {
        User me = me(body);
        if (me == null) return fail("unauthorized");
        // чужой chatId от обычного пользователя игнорируется
        Long chatId = isStaff(me) && number(body.get("chatId")) != null
            ? number(body.get("chatId")) : me.getChatId();
        Long after = number(body.get("after"));
        List<ChatMessage> found = new ArrayList<>(messages
            .findTop100ByChatIdAndIdGreaterThanOrderByIdDesc(chatId, after == null ? 0L : after));
        Collections.reverse(found);
        return Map.of("ok", true, "messages", found.stream().map(ChatController::json).toList());
    }

    @PostMapping("/send")
    public Map<String, Object> send(@RequestBody Map<String, Object> body) {
        User me = me(body);
        if (me == null) return fail("unauthorized");
        boolean staff = isStaff(me);
        Long chatId = me.getChatId();
        if (staff) {
            Long target = number(body.get("chatId"));
            if (target == null || userService.getUser(target) == null) return fail("no_chat");
            chatId = target;
        } else if (me.isBanned()) {
            return fail("banned");
        }

        String text = body.get("text") instanceof String t ? t.trim() : "";
        // приложение сжимает картинки перед отправкой; лимит 20 МБ на исходный файл проверяется там же
        List<byte[]> images = new ArrayList<>();
        if (body.get("images") instanceof List<?> list) {
            if (list.size() > MAX_IMAGES) return fail("too_many");
            for (Object item : list) {
                if (!(item instanceof String data)) return fail("bad_image");
                if (data.length() > MAX_IMAGE_BASE64) return fail("too_big");
                byte[] image;
                try {
                    image = Base64.getDecoder().decode(data.substring(data.indexOf(',') + 1));
                } catch (IllegalArgumentException e) {
                    return fail("bad_image");
                }
                // принимаем только JPEG: приложение само переводит картинки в этот формат
                if (image.length < 3 || image[0] != (byte) 0xFF || image[1] != (byte) 0xD8) return fail("bad_image");
                images.add(image);
            }
        }
        if (text.isEmpty() && images.isEmpty()) return fail("empty");
        if (text.length() > MAX_TEXT) return fail("too_long");

        Long slot = null;
        if (!staff) {
            slot = reserve(me.getChatId());
            if (slot == null) return fail("rate_limit");
        }
        // на какой вопрос отвечает поддержка: выбранное сообщение или последнее от человека
        String quote = staff ? support.quoteFor(chatId, number(body.get("replyTo"))) : null;

        // каждая картинка — отдельное сообщение, текст идёт с первой; лимит тратится один раз
        int saved = 0;
        try {
            for (int i = 0; i < Math.max(1, images.size()); i++) {
                byte[] image = images.isEmpty() ? null : images.get(i);
                String part = i == 0 ? text : "";
                String partQuote = i == 0 ? quote : null;
                String photoId = staff ? notifyUser(chatId, part, partQuote, image) : notifyStaff(chatId, part, image);
                if (image != null && photoId == null) break;
                ChatMessage message = new ChatMessage(chatId, staff, part, photoId);
                message.setQuote(partQuote);
                messages.save(message);
                saved++;
            }
        } catch (Exception e) {
            System.out.println("⚠️ Chat send failed: " + e.getMessage());
        }
        if (saved == 0) {
            release(me.getChatId(), slot);
            return fail("send_failed");
        }
        return Map.of("ok", true, "partial", saved < images.size());
    }

    /** Аватарка собеседника для шапки и списка чатов; пустая строка — фото нет или оно скрыто. */
    @PostMapping("/avatar")
    public Map<String, Object> avatar(@RequestBody Map<String, Object> body) {
        User me = me(body);
        if (me == null) return fail("unauthorized");
        Long chatId = isStaff(me) && number(body.get("chatId")) != null
            ? number(body.get("chatId")) : me.getChatId();
        if (userService.getUser(chatId) == null) return fail("no_chat");
        String data = UserService.isApp(chatId) ? "" : avatars.getIfPresent(chatId);
        if (data == null) {
            WorldAtlasBot bot = BotConfig.getBot();
            if (bot == null) return fail("no_bot");
            try {
                UserProfilePhotos photos = bot.execute(GetUserProfilePhotos.builder().userId(chatId).limit(1).build());
                data = "";
                if (!photos.getPhotos().isEmpty()) {
                    // первый размер в списке самый маленький, для кружка его хватает
                    String fileId = photos.getPhotos().get(0).get(0).getFileId();
                    try (InputStream in = bot.downloadFileAsStream(bot.execute(new GetFile(fileId)))) {
                        data = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(in.readAllBytes());
                    }
                }
                avatars.put(chatId, data);
            } catch (Exception e) {
                return fail("load_failed");
            }
        }
        return Map.of("ok", true, "data", data);
    }

    /** Картинка отдаётся только участнику диалога или сотруднику поддержки. */
    @PostMapping("/image")
    public Map<String, Object> image(@RequestBody Map<String, Object> body) {
        User me = me(body);
        Long id = number(body.get("id"));
        if (me == null || id == null) return fail("unauthorized");
        ChatMessage m = messages.findById(id).orElse(null);
        if (m == null || m.getPhotoId() == null) return fail("not_found");
        if (!isStaff(me) && !m.getChatId().equals(me.getChatId())) return fail("unauthorized");
        WorldAtlasBot bot = BotConfig.getBot();
        if (bot == null) return fail("no_bot");
        try (InputStream in = bot.downloadFileAsStream(bot.execute(new GetFile(m.getPhotoId())))) {
            return Map.of("ok", true, "data",
                "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(in.readAllBytes()));
        } catch (Exception e) {
            return fail("load_failed");
        }
    }

    /** Занимает место в лимите 2 сообщения за минуту; null — лимит исчерпан. */
    private Long reserve(Long chatId) {
        long now = System.currentTimeMillis();
        Deque<Long> times = recent.computeIfAbsent(chatId, k -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && times.peekFirst() <= now - 60_000) times.pollFirst();
            if (times.size() >= PER_MINUTE) return null;
            times.addLast(now);
            return now;
        }
    }

    private void release(Long chatId, Long slot) {
        Deque<Long> times = slot == null ? null : recent.get(chatId);
        if (times == null) return;
        synchronized (times) {
            times.removeLastOccurrence(slot);
        }
    }

    /** Сообщает owner и support о новом сообщении; возвращает file_id картинки. */
    private String notifyStaff(Long chatId, String text, byte[] image) {
        Set<Long> staff = new LinkedHashSet<>();
        staff.add(UserService.MAIN_ADMIN_ID);
        users.findByRole(User.Role.OWNER).forEach(u -> staff.add(u.getChatId()));
        users.findByRole(User.Role.SUPPORT).forEach(u -> staff.add(u.getChatId()));
        String note = "💬 Чат поддержки: " + nameOf(chatId) + "\n" + text
            + "\n\nОтветить можно во вкладке «Чат» мини-приложения.";
        String photoId = null;
        for (Long id : staff) {
            if (UserService.isApp(id)) continue; // в Telegram его нет, увидит во вкладке «Чат»
            String sent = deliver(id, note, image, photoId);
            if (photoId == null) photoId = sent;
        }
        return photoId;
    }

    private String notifyUser(Long chatId, String text, String quote, byte[] image) {
        User u = userService.getUser(chatId);
        boolean en = u != null && "en".equals(u.getLanguage());
        if (UserService.isApp(chatId)) {
            // в Telegram слать некому; картинке всё равно нужен file_id, поэтому копия уходит владельцу
            return image == null ? null : deliver(UserService.MAIN_ADMIN_ID, "Ответ для " + nameOf(chatId) + "\n" + text, image, null);
        }
        return deliver(chatId, SupportService.replyNote(en, quote, text), image, null);
    }

    /** Отправляет сообщение в Telegram (без разметки); ошибки не прерывают чат. */
    private String deliver(Long to, String note, byte[] image, String photoId) {
        WorldAtlasBot bot = BotConfig.getBot();
        if (bot == null) return null;
        try {
            if (image == null) {
                SendMessage message = new SendMessage();
                message.setChatId(String.valueOf(to));
                message.setText(note);
                bot.execute(message);
                return null;
            }
            SendPhoto photo = new SendPhoto();
            photo.setChatId(String.valueOf(to));
            photo.setPhoto(photoId != null ? new InputFile(photoId)
                : new InputFile(new ByteArrayInputStream(image), "chat.jpg"));
            photo.setCaption(note.length() > 1024 ? note.substring(0, 1024) : note);
            Message sent = bot.execute(photo);
            return sent.getPhoto().get(sent.getPhoto().size() - 1).getFileId();
        } catch (Exception e) {
            System.out.println("⚠️ Chat notify failed for " + to + ": " + e.getMessage());
            return null;
        }
    }
}
