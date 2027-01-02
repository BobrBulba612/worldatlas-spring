package com.worldatlas.bot.service;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.worldatlas.bot.entity.User;
import com.worldatlas.bot.repository.UserRepository;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

@Service
public class UserService {
    public static final Long MAIN_ADMIN_ID = 1319065617L;
    private final UserRepository userRepository;

    /** Пользователи в памяти, чтобы не ходить в базу на каждое сообщение. */
    private final Cache<Long, User> cache = Caffeine.newBuilder()
        .expireAfterAccess(12, TimeUnit.HOURS)
        .maximumSize(10_000)
        .build();

    private User cached(Long chatId) {
        return cache.get(chatId, id -> userRepository.findById(id).orElse(null));
    }

    /** Сбросить человека из памяти (после удаления данных). */
    public void forget(Long chatId) {
        cache.invalidate(chatId);
    }

    /** Любая запись идёт через этот метод, чтобы кэш не устаревал. */
    private User store(User user) {
        User saved;
        try {
            saved = userRepository.save(user);
        } catch (RuntimeException e) {
            cache.invalidate(user.getChatId());
            throw e;
        }
        // сразу кладём новую версию, чтобы следующее нажатие не ждало базу
        cache.put(user.getChatId(), saved != null ? saved : user);
        return saved;
    }

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User findOrCreate(Long chatId, String username, String firstName, String lastName) {
        User user = cached(chatId);
        if (user != null && MAIN_ADMIN_ID.equals(chatId) && user.getRole() != User.Role.OWNER) {
            user.setRole(User.Role.OWNER);
            user = store(user);
        }
        if (user == null) {
            return store(new User(chatId, username, firstName, lastName, "ru", "24", null, true, true, true, true, false, User.Role.USER, false, new HashSet<>(), null, null, null, null, null));
        }
        if (java.util.Objects.equals(user.getUsername(), username)
                && java.util.Objects.equals(user.getFirstName(), firstName)
                && java.util.Objects.equals(user.getLastName(), lastName)) {
            return user;
        }
        user.setUsername(username);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        return store(user);
    }

    public User getUser(Long chatId) {
        return cached(chatId);
    }

    public void setLanguage(Long chatId, String lang) {
        userRepository.findById(chatId).ifPresent(u -> {
            u.setLanguage(lang);
            store(u);
        });
    }

    public void setRole(Long chatId, User.Role role) {
        userRepository.findById(chatId).ifPresent(u -> {
            u.setRole(role);
            store(u);
        });
    }

    public void setBanned(Long chatId, boolean banned) {
        userRepository.findById(chatId).ifPresent(u -> {
            u.setBanned(banned);
            store(u);
        });
    }

    /** Аккаунты, созданные в приложении без Telegram: id далеко ниже любых телеграмных. */
    private static final long APP_TOP = -8_000_000_000_000_000L;

    public static boolean isApp(Long chatId) {
        return chatId != null && chatId <= APP_TOP;
    }

    public User findByUsername(String username) {
        return findByUsername(username, false);
    }

    /** Один и тот же юзернейм может быть и в Telegram, и в приложении — ищем в указанном месте. */
    public User findByUsername(String username, boolean app) {
        if (username == null || username.isEmpty()) return null;
        return userRepository.findAllByUsernameIgnoreCase(username.replace("@", "")).stream()
            .filter(u -> isApp(u.getChatId()) == app)
            .max(java.util.Comparator.comparing(User::getChatId)).orElse(null);
    }

    private static final Set<String> RESERVED = Set.of("admin", "owner", "support", "moderator",
        "worldtimemap", "worldtimemapbot", "поддержка", "админ", "администратор", "модератор", "владелец");

    /** Проверенные юзернейм и ник; self — чей это аккаунт (null для нового), своё занятым не считается. */
    private String[] checkNames(String username, String nick, Long self) {
        String login = username == null ? "" : username.trim().replaceFirst("^@", "");
        String name = nick == null ? "" : nick.trim().replaceAll("\\s+", " ");
        if (!login.matches("[A-Za-z][A-Za-z0-9_]{3,19}")) throw new IllegalArgumentException("username");
        if (!name.matches("[\\p{L}\\p{N} _.\\-]{2,24}")) throw new IllegalArgumentException("nick");
        if (RESERVED.contains(login.toLowerCase(java.util.Locale.ROOT))
                || userRepository.findAllByUsernameIgnoreCase(login).stream().anyMatch(u -> !u.getChatId().equals(self))) {
            throw new IllegalArgumentException("username_taken");
        }
        if (RESERVED.contains(name.toLowerCase(java.util.Locale.ROOT))
                || (self == null ? userRepository.existsByFirstNameIgnoreCase(name)
                    : userRepository.existsByFirstNameIgnoreCaseAndChatIdNot(name, self))) {
            throw new IllegalArgumentException("nick_taken");
        }
        return new String[] {login, name};
    }

    public synchronized void renameApp(Long chatId, String username, String nick) {
        String[] names = checkNames(username, nick, chatId);
        userRepository.findById(chatId).ifPresent(u -> {
            u.setUsername(names[0]);
            u.setFirstName(names[1]);
            store(u);
        });
    }

    /** Новый аккаунт приложения. Ошибка: username, nick, username_taken или nick_taken. */
    public synchronized User createApp(String username, String nick, String lang) {
        String[] names = checkNames(username, nick, null);
        String login = names[0], name = names[1];
        long id = APP_TOP - java.util.concurrent.ThreadLocalRandom.current().nextLong(1, 1_000_000_000_000L);
        User user = findOrCreate(id, login, name, null);
        if ("en".equals(lang)) {
            user.setLanguage("en");
            user = store(user);
        }
        return user;
    }

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    public List<String> getFavorites(Long chatId) {
        User user = cached(chatId);
        return user == null ? new ArrayList<>() : new ArrayList<>(user.getFavorites());
    }

    public boolean hasFavorite(Long chatId, String cityName) {
        User user = cached(chatId);
        return user != null && user.getFavorites() != null && user.getFavorites().contains(cityName.toLowerCase());
    }

    public void addFavorite(Long chatId, String cityName) {
        userRepository.findById(chatId).ifPresent(user -> {
            user.getFavorites().add(cityName.toLowerCase());
            store(user);
        });
    }
    public void removeFavorite(Long chatId, String cityName) {
        userRepository.findById(chatId).ifPresent(user -> {
            user.getFavorites().remove(cityName.toLowerCase());
            store(user);
        });
    }

    public void setTimeFormat(Long chatId, String format) {
        userRepository.findById(chatId).ifPresent(user -> {
            user.setTimeFormat(format);
            store(user);
        });
    }

    public void setHomeCity(Long chatId, String cityName) {
        setHomeCity(chatId, cityName, null);
    }

    public void setHomeCity(Long chatId, String cityName, String timezone) {
        setHomeCity(chatId, cityName, timezone, null, null);
    }

    public void setHomeCity(Long chatId, String cityName, String timezone, Double lat, Double lon) {
        userRepository.findById(chatId).ifPresent(user -> {
            user.setHomeCity(cityName);
            user.setHomeTimezone(timezone);
            user.setHomeLat(lat);
            user.setHomeLon(lon);
            store(user);
        });
    }

    public String getHomeCity(Long chatId) {
        User user = cached(chatId);
        return user == null ? null : user.getHomeCity();
    }

    public void removeHomeCity(Long chatId) {
        userRepository.findById(chatId).ifPresent(user -> {
            user.setHomeCity(null);
            user.setHomeTimezone(null);
            user.setHomeLat(null);
            user.setHomeLon(null);
            store(user);
        });
    }

    public void setSubscribed(Long chatId, boolean subscribed) {
        userRepository.findById(chatId).ifPresent(user -> {
            user.setSubscribed(subscribed);
            store(user);
        });
    }

    public boolean isSubscribed(Long chatId) {
        User user = cached(chatId);
        return user != null && user.isSubscribed();
    }

    public User saveUser(User user) {
        return store(user);
    }


    public void setShowHomeComparison(Long chatId, boolean value) {
        User user = userRepository.findById(chatId).orElse(null);
        if (user != null) {
            user.setShowHomeComparison(value);
            store(user);
        }
    }


    public List<User> getUsersPage(int page, int size) {
        org.springframework.data.domain.PageRequest pr = 
            org.springframework.data.domain.PageRequest.of(page, size);
        return userRepository.findAll(pr).getContent();
    }

}