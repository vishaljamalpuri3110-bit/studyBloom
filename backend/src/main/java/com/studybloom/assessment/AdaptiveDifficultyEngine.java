package com.studybloom.assessment;

import org.springframework.stereotype.Component;

/**
 * Deterministic adaptive difficulty rule:
 * - 3 consecutive correct answers increase difficulty (up to level 3).
 * - 2 consecutive wrong answers decrease difficulty (down to level 1) and flag prerequisite check.
 */
@Component
public class AdaptiveDifficultyEngine {

    public record TransitionResult(int nextDifficulty, boolean checkPrerequisites) {}

    public TransitionResult recordAnswer(QuizAttempt attempt, boolean correct) {
        boolean checkPrereqs = false;
        if (correct) {
            attempt.setConsecutiveCorrect(attempt.getConsecutiveCorrect() + 1);
            attempt.setConsecutiveWrong(0);
            if (attempt.getConsecutiveCorrect() >= 3) {
                attempt.setCurrentDifficulty(Math.min(3, attempt.getCurrentDifficulty() + 1));
                attempt.setConsecutiveCorrect(0);
            }
        } else {
            attempt.setConsecutiveWrong(attempt.getConsecutiveWrong() + 1);
            attempt.setConsecutiveCorrect(0);
            if (attempt.getConsecutiveWrong() >= 2) {
                attempt.setCurrentDifficulty(Math.max(1, attempt.getCurrentDifficulty() - 1));
                attempt.setConsecutiveWrong(0);
                checkPrereqs = true;
            }
        }
        return new TransitionResult(attempt.getCurrentDifficulty(), checkPrereqs);
    }
}
