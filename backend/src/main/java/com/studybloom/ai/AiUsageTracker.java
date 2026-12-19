package com.studybloom.ai;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AiUsageTracker {

    private final AiUsageLogRepository repository;

    public AiUsageTracker(AiUsageLogRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(UUID userId, String taskType, String provider, String modelId,
                       long latencyMs, boolean success, String errorCode) {
        if (userId == null) return;
        repository.save(new AiUsageLog(userId, taskType, provider, modelId, latencyMs, success, errorCode));
    }
}
