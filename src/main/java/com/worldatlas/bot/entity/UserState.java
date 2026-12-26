package com.worldatlas.bot.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Какого ответа бот ждёт от человека. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "user_states")
public class UserState {
    @Id
    private Long chatId;

    @Column(length = 2000)
    private String state;
}
