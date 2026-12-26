package com.worldatlas.bot.repository;

import com.worldatlas.bot.entity.UserState;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserStateRepository extends JpaRepository<UserState, Long> {
}
