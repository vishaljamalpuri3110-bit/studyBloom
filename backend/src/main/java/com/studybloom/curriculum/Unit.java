package com.studybloom.curriculum;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "units")
public class Unit {

    @Id
    private UUID id;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 600)
    private String description;

    @Column(name = "order_index", nullable = false)
    private int orderIndex;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Unit() {}

    public Unit(UUID subjectId, String title, String description, int orderIndex) {
        this.id = UUID.randomUUID();
        this.subjectId = subjectId;
        this.title = title;
        this.description = description;
        this.orderIndex = orderIndex;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getSubjectId() { return subjectId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public int getOrderIndex() { return orderIndex; }
    public void setOrderIndex(int orderIndex) { this.orderIndex = orderIndex; }
}
