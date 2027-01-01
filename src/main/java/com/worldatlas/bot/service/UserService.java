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

    public User findByUsername(String username) {
        if (username == null || username.isEmpty()) return null;
        return userRepository.findByUsernameIgnoreCase(username.replace("@", "")).orElse(null);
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