package com.worldatlas.bot.service;

import com.worldatlas.bot.entity.UserState;
import com.worldatlas.bot.repository.UserStateRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Состояния диалогов: читаются из памяти, изменения сразу записываются в базу. */
@Component
public class UserStates {
    private final UserStateRepository repository;
    private final Map<Long, String> cache = new ConcurrentHashMap<>();

    public UserStates(UserStateRepository repository) {
        this.repository = repository;
    }

    @PostConstruct
    void load() {
        try {
            repository.findAll().forEach(s -> cache.put(s.getChatId(), s.getState()));
        } catch (Exception e) {
            System.out.println("⚠️ States not loaded: " + e.getMessage());
        }
    }

    public String get(Long chatId) {
        return cache.get(chatId);
    }

    public void put(Long chatId, String state) {
        if (state.equals(cache.put(chatId, state))) return;
        try {
            repository.save(new UserState(chatId, state));
        } catch (Exception e) {
            System.out.println("⚠️ State not saved: " + e.getMessage());
        }
    }

    public void remove(Long chatId) {
        if (cache.remove(chatId) == null) return;
        try {
            repository.deleteById(chatId);
        } catch (Exception e) {
            System.out.println("⚠️ State not removed: " + e.getMessage());
        }
    }
}
