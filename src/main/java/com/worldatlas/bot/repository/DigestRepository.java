package com.worldatlas.bot.repository;

import com.worldatlas.bot.entity.Digest;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DigestRepository extends JpaRepository<Digest, Long> {
}
