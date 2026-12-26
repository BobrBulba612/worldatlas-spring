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
    
    private static final int QUOTE_LENGTH = 200;

    /** Короткая цитата в одну строку. */
    public static String preview(String text) {
        if (text == null) return null;
        String line = text.replaceAll("\\s+", " ").trim();
        if (line.length() <= QUOTE_LENGTH) return line;
        int end = QUOTE_LENGTH - 1;
        if (Character.isHighSurrogate(line.charAt(end - 1))) end--;
        return line.substring(0, end) + "…";
    }

    /** Текст уведомления человеку: сначала его вопрос, потом ответ. */
    public static String replyNote(boolean en, String quote, String reply) {
        if (quote == null || quote.isBlank()) {
            return (en ? "💬 Support replied:" : "💬 Ответ поддержки:") + "\n" + reply;
        }
        return (en ? "💬 Support replied to your question:" : "💬 Ответ поддержки на ваш вопрос:")
            + "\n«" + quote + "»\n\n" + reply;
    }

    /**
     * Вопрос, на который отвечают: выбранное сообщение человека из этого диалога,
     * а если не выбрано — его последнее. null, если человек ещё ничего не писал.
     */
    public String quoteFor(Long chatId, Long messageId) {
        ChatMessage m = messageId == null ? null : chat.findById(messageId).orElse(null);
        if (m == null || m.isStaff() || !chatId.equals(m.getChatId())) {
            m = chat.findTopByChatIdAndStaffFalseOrderByIdDesc(chatId);
        }
        if (m == null) return null;
        String text = preview(m.getText());
        return text == null || text.isEmpty() ? "🖼" : text;
    }

    /** Добавляет сообщение в чат мини-приложения. */
    public void addToChat(Long chatId, boolean staff, String text) {
        addToChat(chatId, staff, text, staff ? quoteFor(chatId, null) : null);
    }

    public void addToChat(Long chatId, boolean staff, String text, String quote) {
        try {
            ChatMessage message = new ChatMessage(chatId, staff, text, null);
            message.setQuote(preview(quote));
            chat.save(message);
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
            addToChat(msg.getChatId(), true, reply, msg.getText());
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
