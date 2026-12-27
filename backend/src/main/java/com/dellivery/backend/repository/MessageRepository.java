package com.dellivery.backend.repository;

import com.dellivery.backend.entity.Message;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    List<Message> findAllByConversation_IdOrderByCreatedAtAsc(UUID conversationId);

    @Query("""
            select m from Message m
            join fetch m.conversation
            order by m.createdAt asc
            """)
    List<Message> findAllWithConversationOrderByCreatedAtAsc();
}