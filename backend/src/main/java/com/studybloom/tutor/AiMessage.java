package com.studybloom.tutor;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_messages")
public class AiMessage {

    @Id
    private UUID id;

    @Column(name = "conversation_id", nullable = false)
    private UUID conversationId;

    @Column(nullable = false, length = 16)
    private String sender;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "citations_json", nullable = false, columnDefinition = "TEXT")
    private String citationsJson = "[]";

    @Column(name = "mermaid_syntax", columnDefinition = "TEXT")
    private String mermaidSyntax;

    @Column(name = "ai_source", nullable = false, length = 32)
    private String aiSource = "GEMINI";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AiMessage() {}

    public AiMessage(UUID conversationId, String sender, String content, String citationsJson, String mermaidSyntax, String aiSource) {
        this.id = UUID.randomUUID();
        this.conversationId = conversationId;
        this.sender = sender;
        this.content = content;
        this.citationsJson = citationsJson != null ? citationsJson : "[]";
        this.mermaidSyntax = mermaidSyntax;
        this.aiSource = aiSource;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getConversationId() { return conversationId; }
    public String getSender() { return sender; }
    public String getContent() { return content; }
    public String getCitationsJson() { return citationsJson; }
    public String getMermaidSyntax() { return mermaidSyntax; }
    public String getAiSource() { return aiSource; }
    public Instant getCreatedAt() { return createdAt; }
}
