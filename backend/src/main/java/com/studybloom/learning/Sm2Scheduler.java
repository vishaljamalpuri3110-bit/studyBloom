package com.studybloom.learning;

import com.studybloom.common.StudyBloomException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Deterministic SM-2 spaced repetition scheduler supporting Again, Hard, Good, and Easy ratings.
 */
@Component
public class Sm2Scheduler {

    public void applyReview(FlashcardReview review, String rating, Instant now) {
        if (rating == null) {
            throw StudyBloomException.badRequest("INVALID_RATING", "Rating must be AGAIN, HARD, GOOD, or EASY.");
        }
        String normalized = rating.trim().toUpperCase();
        int q = switch (normalized) {
            case "AGAIN" -> 1;
            case "HARD" -> 3;
            case "GOOD" -> 4;
            case "EASY" -> 5;
            default -> throw StudyBloomException.badRequest("INVALID_RATING",
                    "Rating must be AGAIN, HARD, GOOD, or EASY.");
        };

        double ef = review.getEaseFactor();
        int rep = review.getRepetition();
        int interval;

        if (q < 3) {
            rep = 0;
            interval = 0;
            review.setNextReviewAt(now.plus(Duration.ofMinutes(10)));
        } else {
            if (rep == 0) {
                interval = 1;
            } else if (rep == 1) {
                interval = 6;
            } else {
                interval = Math.max(1, (int) Math.round(review.getIntervalDays() * ef));
            }
            if (q == 5 && rep == 0) {
                interval = 4;
            } else if (q == 3) {
                interval = Math.max(1, (int) Math.round(interval * 0.8));
            }
            rep += 1;
            review.setNextReviewAt(now.plus(Duration.ofDays(interval)));
        }

        double delta = 0.1 - (5 - q) * (0.08 + (5 - q) * 0.02);
        ef = Math.max(1.3, Math.round((ef + delta) * 100.0) / 100.0);

        review.setRepetition(rep);
        review.setIntervalDays(interval);
        review.setEaseFactor(ef);
        review.setLastRating(normalized);
        review.setReviewedAt(now);
    }
}
