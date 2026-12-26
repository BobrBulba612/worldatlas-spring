package com.worldatlas.bot.repository;

import com.worldatlas.bot.entity.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    List<ChatMessage> findTop100ByChatIdAndIdGreaterThanOrderByIdDesc(Long chatId, Long id);

    ChatMessage findTopByChatIdAndStaffFalseOrderByIdDesc(Long chatId);

    /** Последнее сообщение каждого диалога, свежие сверху. */
    @Query("SELECT m FROM ChatMessage m WHERE m.id IN "
        + "(SELECT MAX(x.id) FROM ChatMessage x GROUP BY x.chatId) ORDER BY m.id DESC")
    List<ChatMessage> findLastOfEachChat();
}
