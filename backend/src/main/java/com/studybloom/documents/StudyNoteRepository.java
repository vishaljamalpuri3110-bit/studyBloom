package com.studybloom.documents;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface StudyNoteRepository extends JpaRepository<StudyNote, UUID> {
    List<StudyNote> findByUserIdOrderByCreatedAtDesc(UUID userId);
    List<StudyNote> findByUserIdAndSubjectIdOrderByCreatedAtDesc(UUID userId, UUID subjectId);
}
