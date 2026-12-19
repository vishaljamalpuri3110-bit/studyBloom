package com.studybloom.examination;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PyqPaperRepository extends JpaRepository<PyqPaper, UUID> {
    List<PyqPaper> findByUserIdAndSubjectIdOrderByCreatedAtDesc(UUID userId, UUID subjectId);
}
