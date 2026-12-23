package com.studybloom.curriculum;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TopicPrerequisiteRepository extends JpaRepository<TopicPrerequisite, TopicPrerequisite.Pk> {
    List<TopicPrerequisite> findByTopicId(UUID topicId);
    List<TopicPrerequisite> findByTopicIdIn(List<UUID> topicIds);
    void deleteByTopicIdIn(List<UUID> topicIds);
}
