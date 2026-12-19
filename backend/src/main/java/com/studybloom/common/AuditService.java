package com.studybloom.common;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AuditService {

    private final AuditEventRepository auditEventRepository;

    public AuditService(AuditEventRepository auditEventRepository) {
        this.auditEventRepository = auditEventRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(UUID userId, String action, String outcome, String details) {
        String safeDetails = details == null ? null : details.substring(0, Math.min(details.length(), 490));
        auditEventRepository.save(new AuditEvent(userId, action, outcome, safeDetails));
    }
}
