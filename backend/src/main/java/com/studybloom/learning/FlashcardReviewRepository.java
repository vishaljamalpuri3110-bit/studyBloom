package com.studybloom.learning;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FlashcardReviewRepository extends JpaRepository<FlashcardReview, UUID> {
    Optional<FlashcardReview> findByFlashcardId(UUID flashcardId);
    List<FlashcardReview> findByUserIdAndNextReviewAtLessThanEqualOrderByNextReviewAtAsc(UUID userId, Instant cutoff);
    long countByUserIdAndNextReviewAtLessThanEqual(UUID userId, Instant cutoff);
    List<FlashcardReview> findByUserId(UUID userId);
}
