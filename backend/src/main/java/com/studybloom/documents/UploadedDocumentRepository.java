package com.studybloom.documents;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UploadedDocumentRepository extends JpaRepository<UploadedDocument, UUID> {
    List<UploadedDocument> findByUserIdOrderByCreatedAtDesc(UUID userId);
    List<UploadedDocument> findByUserIdAndSubjectIdOrderByCreatedAtDesc(UUID userId, UUID subjectId);
}
