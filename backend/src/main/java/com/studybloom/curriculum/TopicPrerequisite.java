package com.studybloom.curriculum;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "topic_prerequisites")
@IdClass(TopicPrerequisite.Pk.class)
public class TopicPrerequisite {

    public static class Pk implements Serializable {
        private UUID topicId;
        private UUID prerequisiteTopicId;

        public Pk() {}
        public Pk(UUID topicId, UUID prerequisiteTopicId) {
            this.topicId = topicId;
            this.prerequisiteTopicId = prerequisiteTopicId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Pk pk)) return false;
            return Objects.equals(topicId, pk.topicId) && Objects.equals(prerequisiteTopicId, pk.prerequisiteTopicId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(topicId, prerequisiteTopicId);
        }
    }

    @Id
    @Column(name = "topic_id", nullable = false)
    private UUID topicId;

    @Id
    @Column(name = "prerequisite_topic_id", nullable = false)
    private UUID prerequisiteTopicId;

    protected TopicPrerequisite() {}

    public TopicPrerequisite(UUID topicId, UUID prerequisiteTopicId) {
        this.topicId = topicId;
        this.prerequisiteTopicId = prerequisiteTopicId;
    }

    public UUID getTopicId() { return topicId; }
    public UUID getPrerequisiteTopicId() { return prerequisiteTopicId; }
}
