package com.worldatlas.bot.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "command_usage")
public class CommandUsage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "command", nullable = false, length = 100)
    private String command;
    
    @Column(name = "chat_id", nullable = false)
    private Long chatId;
    
    @Column(name = "timestamp", nullable = false)
    private LocalDateTime timestamp;
    
    public CommandUsage() {}
    
    public CommandUsage(String command, Long chatId) {
        this.command = command;
        this.chatId = chatId;
        this.timestamp = LocalDateTime.now();
    }
    
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCommand() { return command; }
    public void setCommand(String command) { this.command = command; }
    public Long getChatId() { return chatId; }
    public void setChatId(Long chatId) { this.chatId = chatId; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
}
