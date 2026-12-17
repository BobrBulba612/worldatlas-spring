package com.worldatlas.bot.repository;

import com.worldatlas.bot.entity.CommandUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface CommandUsageRepository extends JpaRepository<CommandUsage, Long> {
    
    @Query(value = "SELECT command, COUNT(*) as cnt FROM command_usage WHERE timestamp > NOW() - INTERVAL '7 days' GROUP BY command ORDER BY cnt DESC LIMIT 10", nativeQuery = true)
    List<Object[]> findTopCommandsLastWeek();
}
