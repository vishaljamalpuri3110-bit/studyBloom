package com.studybloom.curriculum;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "topics")
public class Topic {

    @Id
    private UUID id;

    @Column(name = "unit_id", nullable = false)
    private UUID unitId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "module_name", length = 160)
    private String moduleName;

    @Column(length = 1000)
    private String description;

    @Column(name = "learning_objectives", columnDefinition = "TEXT")
    private String learningObjectives;

    @Column(name = "estimated_minutes", nullable = false)
    private int estimatedMinutes = 30;

    @Column(name = "curriculum_weight", nullable = false)
    private double curriculumWeight = 1.0;

    @Column(name = "difficulty_level", nullable = false)
    private int difficultyLevel = 1;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Topic() {}

    public Topic(
            UUID unitId,
            UUID subjectId,
            UUID userId,
            String title,
            String moduleName,
            String description,
            String learningObjectives,
            int estimatedMinutes,
            double curriculumWeight,
            int difficultyLevel,
            int orderIndex
    ) {
        this.id = UUID.randomUUID();
        this.unitId = unitId;
        this.subjectId = subjectId;
        this.userId = userId;
        this.title = title;
        this.moduleName = moduleName;
        this.description = description;
        this.learningObjectives = learningObjectives;
        this.estimatedMinutes = estimatedMinutes;
        this.curriculumWeight = curriculumWeight;
        this.difficultyLevel = difficultyLevel;
        this.orderIndex = orderIndex;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUnitId() { return unitId; }
    public void setUnitId(UUID unitId) { this.unitId = unitId; }
    public UUID getSubjectId() { return subjectId; }
    public UUID getUserId() { return userId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getModuleName() { return moduleName; }
    public void setModuleName(String moduleName) { this.moduleName = moduleName; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getLearningObjectives() { return learningObjectives; }
    public void setLearningObjectives(String learningObjectives) { this.learningObjectives = learningObjectives; }
    public int getEstimatedMinutes() { return estimatedMinutes; }
    public void setEstimatedMinutes(int estimatedMinutes) { this.estimatedMinutes = estimatedMinutes; }
    public double getCurriculumWeight() { return curriculumWeight; }
    public void setCurriculumWeight(double curriculumWeight) { this.curriculumWeight = curriculumWeight; }
    public int getDifficultyLevel() { return difficultyLevel; }
    public void setDifficultyLevel(int difficultyLevel) { this.difficultyLevel = difficultyLevel; }
    public int getOrderIndex() { return orderIndex; }
    public void setOrderIndex(int orderIndex) { this.orderIndex = orderIndex; }
}
