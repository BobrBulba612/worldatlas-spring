package com.worldatlas.bot.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import java.util.HashSet;
import java.util.Set;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "users", indexes = {
    @Index(name = "idx_users_chat_id", columnList = "chatId"),
    @Index(name = "idx_users_username", columnList = "username")
})
public class User {
    
    @Id
    private Long chatId;
    private String username;
    private String firstName;
    private String lastName;
    private String language = "ru";
    private String timeFormat = "24";
    private String homeCity;
    private boolean showHomeComparison = true;

    @Column(name = "show_weather")
    private Boolean showWeather = true;

    @Column(name = "show_sunrise_sunset")
    private Boolean showSunriseSunset = true;

    @Column(nullable = true)
    private Boolean showLandmark = true;
    private boolean subscribed = false;
    
    @Enumerated(EnumType.STRING)
    private Role role = Role.USER;
    
    private boolean banned = false;
    
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_favorites", joinColumns = @JoinColumn(name = "chat_id"))
    @Column(name = "city_name")
    private Set<String> favorites = new HashSet<>();

    /** Часовой пояс домашнего города, введённый вручную; null — берём из базы городов. */
    @Column(name = "home_timezone", length = 64)
    private String homeTimezone;

    /** Версия принятых правил; null — ещё не принимал. */
    @Column(name = "terms_version")
    private Integer termsVersion;

    /** Простой режим мини-приложения: только поиск городов. */
    @Column(name = "simple_mode")
    private Boolean simpleMode;

    /** Точка дома на карте; null — дом задан только названием. */
    @Column(name = "home_lat")
    private Double homeLat;

    @Column(name = "home_lon")
    private Double homeLon;
    
    public Boolean getShowLandmark() { return showLandmark; }
    public void setShowLandmark(Boolean showLandmark) { this.showLandmark = showLandmark; }

    public enum Role { USER, MODERATOR, SUPPORT, ADMIN, OWNER , SUPPORTER}


    public Boolean getShowWeather() {
        return showWeather;
    }

    public void setShowWeather(Boolean showWeather) {
        this.showWeather = showWeather;
    }

    public Boolean getShowSunriseSunset() {
        return showSunriseSunset;
    }

    public void setShowSunriseSunset(Boolean showSunriseSunset) {
        this.showSunriseSunset = showSunriseSunset;
    }


    public boolean isShowHomeComparison() {
        return showHomeComparison;
    }

    public void setShowHomeComparison(boolean showHomeComparison) {
        this.showHomeComparison = showHomeComparison;
    }
}
