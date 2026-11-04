package com.usc.boardgames.gousc.repository;

import com.usc.boardgames.gousc.model.entity.Message;
import com.usc.boardgames.gousc.model.entity.User;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MessageRepository extends JpaRepository<Message, Long> {

    // Paginación por cursor: los "limit" mensajes anteriores al id "before", del más nuevo al más viejo
    @EntityGraph(attributePaths = {"sender", "recipient"})
    List<Message> findByGameIdAndIdLessThanOrderByIdDesc(Long gameId, Long before, Limit limit);

    @EntityGraph(attributePaths = {"sender", "recipient"})
    @Query("""
            SELECT m FROM Message m
            WHERE ((m.sender = :a AND m.recipient = :b)
                OR (m.sender = :b AND m.recipient = :a))
              AND m.id < :before
            ORDER BY m.id DESC""")
    List<Message> findPrivateConversation(@Param("a") User a, @Param("b") User b,
                                          @Param("before") Long before, Limit limit);
}
