package com.studybloom.curriculum;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UnitRepository extends JpaRepository<Unit, UUID> {
    List<Unit> findBySubjectIdOrderByOrderIndexAsc(UUID subjectId);
    void deleteBySubjectId(UUID subjectId);
}
