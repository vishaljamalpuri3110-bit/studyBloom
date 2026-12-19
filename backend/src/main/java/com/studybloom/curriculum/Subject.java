package com.studybloom.curriculum;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "subjects")
public class Subject {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 40)
    private String code;

    @Column(name = "color_token", nullable = false, length = 32)
    private String colorToken = "lavender";

    @Column(name = "target_exam_date")
    private LocalDate targetExamDate;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Subject() {}

    public Subject(UUID userId, String name, String code, String colorToken, LocalDate targetExamDate) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.name = name.trim();
        this.code = code != null && !code.isBlank() ? code.trim() : null;
        this.colorToken = colorToken != null && !colorToken.isBlank() ? colorToken : "lavender";
        this.targetExamDate = targetExamDate;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name.trim(); this.updatedAt = Instant.now(); }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code != null && !code.isBlank() ? code.trim() : null; this.updatedAt = Instant.now(); }
    public String getColorToken() { return colorToken; }
    public void setColorToken(String colorToken) { this.colorToken = colorToken; this.updatedAt = Instant.now(); }
    public LocalDate getTargetExamDate() { return targetExamDate; }
    public void setTargetExamDate(LocalDate targetExamDate) { this.targetExamDate = targetExamDate; this.updatedAt = Instant.now(); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
