package com.worldatlas.bot.repository;

import com.worldatlas.bot.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsernameIgnoreCase(String username);
    java.util.List<User> findAllByUsernameIgnoreCase(String username);
    boolean existsByFirstNameIgnoreCase(String firstName);
    boolean existsByFirstNameIgnoreCaseAndChatIdNot(String firstName, Long chatId);
    java.util.List<User> findByRole(User.Role role);
}