package com.studybloom.curriculum;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TopicRepository extends JpaRepository<Topic, UUID> {
    List<Topic> findBySubjectIdOrderByOrderIndexAsc(UUID subjectId);
    List<Topic> findByUserIdOrderByCreatedAtDesc(UUID userId);
    long countBySubjectId(UUID subjectId);
    void deleteBySubjectId(UUID subjectId);
}
