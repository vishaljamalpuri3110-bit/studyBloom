package com.studybloom.learning;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TopicLessonRepository extends JpaRepository<TopicLesson, UUID> {
    Optional<TopicLesson> findByTopicId(UUID topicId);
    List<TopicLesson> findByUserIdAndSubjectId(UUID userId, UUID subjectId);
}
