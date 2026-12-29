package com.worldatlas.bot.service;

import com.worldatlas.bot.entity.DailyStat;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class VisitService {
    @PersistenceContext private EntityManager em;
    private final Map<String, Set<Long>> today = new ConcurrentHashMap<>();

    @Transactional
    public void hit(Long chatId) {
        String d = LocalDate.now().toString();
        DailyStat s = em.find(DailyStat.class, d);
        if (s == null) { s = new DailyStat(); s.setDay(d); s.setVisits(0); s.setUniq(0); }
        s.setVisits(s.getVisits() + 1);
        today.keySet().removeIf(day -> !day.equals(d));
        Set<Long> set = today.computeIfAbsent(d, k -> Collections.synchronizedSet(new HashSet<>()));
        if (chatId != null && set.add(chatId)) s.setUniq(s.getUniq() + 1);
        em.merge(s);
    }

    @Transactional
    public List<Map<String, Object>> series(int days) {
        List<DailyStat> list = em.createQuery("SELECT s FROM DailyStat s ORDER BY s.day DESC", DailyStat.class)
            .setMaxResults(days).getResultList();
        Collections.reverse(list);
        List<Map<String, Object>> out = new ArrayList<>();
        for (DailyStat s : list) {
            Map<String, Object> m = new HashMap<>();
            m.put("day", s.getDay());
            m.put("visits", s.getVisits());
            m.put("uniq", s.getUniq());
            out.add(m);
        }
        return out;
    }
}
