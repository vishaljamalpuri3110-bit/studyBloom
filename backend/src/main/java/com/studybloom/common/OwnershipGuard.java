package com.studybloom.common;

import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.UUID;

@Component
public class OwnershipGuard {

    /**
     * Verifies resource ownership in the service layer so students cannot read or mutate
     * another student's resources by guessing an ID.
     */
    public void verifyOwner(UUID resourceOwnerId, UUID currentStudentId, String resourceLabel) {
        if (!Objects.equals(resourceOwnerId, currentStudentId)) {
            throw StudyBloomException.forbidden("You do not have access to this " + resourceLabel + ".");
        }
    }
}
