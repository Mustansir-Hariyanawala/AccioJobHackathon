package com.dellivery.backend.repository;

import com.dellivery.backend.entity.Message;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    List<Message> findAllByConversation_IdOrderByCreatedAtAsc(UUID conversationId);
}