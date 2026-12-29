package com.worldatlas.bot.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import java.time.LocalDateTime;
import java.util.Set;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "reminders")
public class Reminder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    private Long chatId;
    private String cityName;
    private String time;
    private String text;
    private String days;
    /** Пояс города на момент создания; null у старых напоминалок. */
    @Column(name = "time_zone", length = 64)
    private String timeZone;
    @Column(name = "repeat_interval")
    private Integer repeatInterval; // в часах, null = одноразовое

    private LocalDateTime createdAt = LocalDateTime.now();

    public Integer getRepeatInterval() { return repeatInterval; }
    public void setRepeatInterval(Integer repeatInterval) { this.repeatInterval = repeatInterval; }

}
