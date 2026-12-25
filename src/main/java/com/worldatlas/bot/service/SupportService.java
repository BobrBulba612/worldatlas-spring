package com.worldatlas.bot.service;

import com.worldatlas.bot.entity.ChatMessage;
import com.worldatlas.bot.entity.SupportMessage;
import com.worldatlas.bot.entity.SupportMessage.TicketStatus;
import com.worldatlas.bot.repository.ChatMessageRepository;
import com.worldatlas.bot.repository.SupportMessageRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class SupportService {
    
    private final SupportMessageRepository repository;
    
    private final ChatMessageRepository chat;
    
    public SupportService(SupportMessageRepository repository, ChatMessageRepository chat) {
        this.repository = repository;
        this.chat = chat;
    }
    
    /** Добавляет сообщение в чат мини-приложения. */
    public void addToChat(Long chatId, boolean staff, String text) {
        try {
            chat.save(new ChatMessage(chatId, staff, text, null));
        } catch (Exception e) {
            System.out.println("⚠️ Chat message not saved: " + e.getMessage());
        }
    }
    
    public boolean canSendMessage(Long chatId) {
        LocalDateTime oneMinuteAgo = LocalDateTime.now().minusMinutes(1);
        int recentCount = repository.countByChatIdAndCreatedAtAfter(chatId, oneMinuteAgo);
        return recentCount == 0;
    }
    
    public SupportMessage createMessage(Long chatId, String username, String text) {
        SupportMessage msg = new SupportMessage();
        msg.setChatId(chatId);
        msg.setUsername(username != null ? username : "unknown");
        msg.setText(text);
        msg.setStatus(TicketStatus.NEW);
        SupportMessage saved = repository.save(msg);
        addToChat(chatId, false, text);
        return saved;
    }
    
    public SupportMessage answerMessage(Long messageId, String reply) {
        return repository.findById(messageId).map(msg -> {
            msg.setAdminReply(reply);
            msg.setAnswered(true);
            msg.setStatus(TicketStatus.RESOLVED);
            msg.setAnsweredAt(LocalDateTime.now());
            SupportMessage saved = repository.save(msg);
            addToChat(msg.getChatId(), true, reply);
            return saved;
        }).orElse(null);
    }
    
    public SupportMessage updateStatus(Long messageId, TicketStatus status) {
        return repository.findById(messageId).map(msg -> {
            msg.setStatus(status);
            if (status == TicketStatus.IN_PROGRESS) {
                msg.setAnswered(false);
            } else if (status == TicketStatus.RESOLVED) {
                msg.setAnswered(true);
                msg.setAnsweredAt(LocalDateTime.now());
            }
            return repository.save(msg);
        }).orElse(null);
    }
    
    public List<SupportMessage> getUserMessages(Long chatId) {
        return repository.findByChatIdOrderByCreatedAtDesc(chatId);
    }
    
    public List<SupportMessage> getUnanswered() {
        return repository.findByAnsweredFalseOrderByCreatedAtAsc();
    }
    
    public List<SupportMessage> getAllTickets() {
        return repository.findAllByOrderByCreatedAtDesc();
    }
    
    public SupportMessage getById(Long id) {
        return repository.findById(id).orElse(null);
    }

    public void deleteById(Long id) {
        repository.deleteById(id);
    }

}
