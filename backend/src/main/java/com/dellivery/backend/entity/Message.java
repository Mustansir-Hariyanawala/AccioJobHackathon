package com.dellivery.backend.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "messages")
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @Column(nullable = false, length = 30)
    private String sender;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @Column(length = 30)
    private String language;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Message() {
    }

    public Message(
            Conversation conversation,
            String sender,
            String content,
            String language
    ) {
        this.conversation = conversation;
        this.sender = sender;
        this.content = content;
        this.language = language;
        this.createdAt = Instant.now();
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() { return id; }
    public Conversation getConversation() { return conversation; }
    public String getSender() { return sender; }
    public String getContent() { return content; }
    public String getLanguage() { return language; }
    public Instant getCreatedAt() { return createdAt; }
}