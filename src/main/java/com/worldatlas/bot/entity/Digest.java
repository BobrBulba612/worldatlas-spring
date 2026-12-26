package com.worldatlas.bot.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Подписка на утреннюю сводку: время по домашнему поясу человека. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "digests")
public class Digest {
    @Id
    private Long chatId;
    @Column(length = 5)
    private String sendAt;
    @Column(length = 64)
    private String zone;
    @Column(length = 10)
    private String lastSent;
}
