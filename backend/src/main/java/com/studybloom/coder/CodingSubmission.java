package com.studybloom.coder;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "coding_submissions")
public class CodingSubmission {

    @Id
    private UUID id;

    @Column(name = "challenge_id", nullable = false)
    private UUID challengeId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 32)
    private String language;

    @Column(name = "source_code", nullable = false, columnDefinition = "TEXT")
    private String sourceCode;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "passed_count", nullable = false)
    private int passedCount;

    @Column(name = "total_count", nullable = false)
    private int totalCount;

    @Column(columnDefinition = "TEXT")
    private String stdout;

    @Column(columnDefinition = "TEXT")
    private String stderr;

    @Column(name = "cpu_time_sec", length = 32)
    private String cpuTimeSec;

    @Column(name = "memory_kb", length = 32)
    private String memoryKb;

    @Column(name = "results_json", nullable = false, columnDefinition = "TEXT")
    private String resultsJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CodingSubmission() {}

    public CodingSubmission(
            UUID challengeId,
            UUID userId,
            String language,
            String sourceCode,
            String status,
            int passedCount,
            int totalCount,
            String stdout,
            String stderr,
            String cpuTimeSec,
            String memoryKb,
            String resultsJson
    ) {
        this.id = UUID.randomUUID();
        this.challengeId = challengeId;
        this.userId = userId;
        this.language = language;
        this.sourceCode = sourceCode;
        this.status = status;
        this.passedCount = passedCount;
        this.totalCount = totalCount;
        this.stdout = stdout;
        this.stderr = stderr;
        this.cpuTimeSec = cpuTimeSec;
        this.memoryKb = memoryKb;
        this.resultsJson = resultsJson;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getChallengeId() { return challengeId; }
    public UUID getUserId() { return userId; }
    public String getLanguage() { return language; }
    public String getStatus() { return status; }
    public int getPassedCount() { return passedCount; }
    public int getTotalCount() { return totalCount; }
    public String getStdout() { return stdout; }
    public String getStderr() { return stderr; }
    public String getCpuTimeSec() { return cpuTimeSec; }
    public String getMemoryKb() { return memoryKb; }
    public String getResultsJson() { return resultsJson; }
    public Instant getCreatedAt() { return createdAt; }
}
