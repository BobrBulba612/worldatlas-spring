package com.worldatlas.bot.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.Instant;

/** Сообщение чата поддержки. chatId — чей это диалог. */
@Data
@NoArgsConstructor
@Entity
@Table(name = "chat_messages", indexes = {
    @Index(name = "idx_chat_messages_chat", columnList = "chatId")
})
public class ChatMessage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long chatId;
    private boolean staff;

    @Column(length = 2000)
    private String text;

    /** file_id картинки в Telegram: сами файлы в базе не храним. */
    @Column(length = 255)
    private String photoId;

    private Instant createdAt = Instant.now();

    /** Начало сообщения, на которое отвечает поддержка. */
    @Column(length = 200)
    private String quote;

    public ChatMessage(Long chatId, boolean staff, String text, String photoId) {
        this.chatId = chatId;
        this.staff = staff;
        this.text = text != null && text.length() > 2000 ? text.substring(0, 2000) : text;
        this.photoId = photoId;
    }
}
