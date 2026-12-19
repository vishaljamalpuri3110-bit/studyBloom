package com.studybloom.ai;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ai_usage_logs")
public class AiUsageLog {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "task_type", nullable = false, length = 64)
    private String taskType;

    @Column(nullable = false, length = 32)
    private String provider;

    @Column(name = "model_id", nullable = false, length = 120)
    private String modelId;

    @Column(name = "latency_ms", nullable = false)
    private long latencyMs;

    @Column(nullable = false)
    private boolean success;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AiUsageLog() {}

    public AiUsageLog(UUID userId, String taskType, String provider, String modelId,
                      long latencyMs, boolean success, String errorCode) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.taskType = taskType;
        this.provider = provider;
        this.modelId = modelId;
        this.latencyMs = latencyMs;
        this.success = success;
        this.errorCode = errorCode;
        this.createdAt = Instant.now();
    }
}
