package com.worldatlas.bot.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class FriendService {
    public static final int LIMIT = 20;

    public record Friend(String name, String city, String zone) {}

    private final JdbcTemplate jdbc;

    public FriendService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Friend> list(long owner) {
        return jdbc.query("select name, city, zone from friends where owner_id = ? order by id",
            (rs, i) -> new Friend(rs.getString(1), rs.getString(2), rs.getString(3)), owner);
    }

    /** false — список заполнен. Имя, которое уже есть, получает новый город. */
    public boolean save(long owner, String name, String city, String zone) {
        if (jdbc.update("update friends set city = ?, zone = ? where owner_id = ? and lower(name) = lower(?)",
                city, zone, owner, name) > 0) return true;
        if (list(owner).size() >= LIMIT) return false;
        jdbc.update("insert into friends (owner_id, name, city, zone) values (?, ?, ?, ?)", owner, name, city, zone);
        return true;
    }

    public boolean remove(long owner, String name) {
        return jdbc.update("delete from friends where owner_id = ? and lower(name) = lower(?)", owner, name) > 0;
    }
}
