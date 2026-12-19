package com.studybloom.mastery;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MasteryHistoryRepository extends JpaRepository<MasteryHistory, UUID> {
    List<MasteryHistory> findByUserIdAndTopicIdOrderByRecordedAtAsc(UUID userId, UUID topicId);
}
