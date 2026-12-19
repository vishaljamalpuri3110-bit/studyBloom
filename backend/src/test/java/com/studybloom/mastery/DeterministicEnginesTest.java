package com.studybloom.mastery;

import com.studybloom.ai.PyqAnalyzerAi;
import com.studybloom.assessment.AdaptiveDifficultyEngine;
import com.studybloom.assessment.QuizAttempt;
import com.studybloom.documents.DocumentPage;
import com.studybloom.documents.PdfTextExtractor;
import com.studybloom.learning.FlashcardReview;
import com.studybloom.learning.Sm2Scheduler;
import com.studybloom.planner.PlannerService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class DeterministicEnginesTest {

    @Test
    void masteryCalculationAndBandsAreDeterministic() {
        double scoreFresh = MasteryService.computeDeterministicScore(80.0, true, 0, Instant.now());
        assertThat(scoreFresh).isEqualTo(85.0);
        assertThat(MasteryService.bandFor(scoreFresh)).isEqualTo("GREEN");

        double scoreStale = MasteryService.computeDeterministicScore(
                75.0, false, 3, Instant.now().minus(17, ChronoUnit.DAYS)
        );
        // 75 - (2*2=4 mistake penalty) - (10*0.75=7.5 decay) = 63.5
        assertThat(scoreStale).isEqualTo(63.5);
        assertThat(MasteryService.bandFor(scoreStale)).isEqualTo("AMBER");
        assertThat(MasteryService.bandFor(59.9)).isEqualTo("RED");
    }

    @Test
    void adaptiveDifficultyIncreasesAfterThreeCorrectAndDecreasesAfterTwoWrong() {
        AdaptiveDifficultyEngine engine = new AdaptiveDifficultyEngine();
        QuizAttempt attempt = new QuizAttempt(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "ADAPTIVE_PRACTICE", 5, 1
        );

        assertThat(engine.recordAnswer(attempt, true).nextDifficulty()).isEqualTo(1);
        assertThat(engine.recordAnswer(attempt, true).nextDifficulty()).isEqualTo(1);
        assertThat(engine.recordAnswer(attempt, true).nextDifficulty()).isEqualTo(2);

        assertThat(engine.recordAnswer(attempt, false).checkPrerequisites()).isFalse();
        var secondWrong = engine.recordAnswer(attempt, false);
        assertThat(secondWrong.nextDifficulty()).isEqualTo(1);
        assertThat(secondWrong.checkPrerequisites()).isTrue();
    }

    @Test
    void sm2SchedulerProgressesAndResetsOnAgain() {
        Sm2Scheduler sm2 = new Sm2Scheduler();
        FlashcardReview review = new FlashcardReview(UUID.randomUUID(), UUID.randomUUID());
        Instant t0 = Instant.parse("2026-12-18T10:00:00Z");

        sm2.applyReview(review, "GOOD", t0);
        assertThat(review.getRepetition()).isEqualTo(1);
        assertThat(review.getIntervalDays()).isEqualTo(1);

        sm2.applyReview(review, "GOOD", t0.plus(1, ChronoUnit.DAYS));
        assertThat(review.getRepetition()).isEqualTo(2);
        assertThat(review.getIntervalDays()).isEqualTo(6);

        sm2.applyReview(review, "AGAIN", t0.plus(7, ChronoUnit.DAYS));
        assertThat(review.getRepetition()).isEqualTo(0);
        assertThat(review.getIntervalDays()).isEqualTo(0);
    }

    @Test
    void plannerPriorityFavorsWeakHighPyqTopics() {
        double weakHighPyq = PlannerService.computePriorityScore(25.0, 3, 45);
        double strongLowPyq = PlannerService.computePriorityScore(90.0, 0, 30);
        assertThat(weakHighPyq).isGreaterThan(strongLowPyq);
    }

    @Test
    void pyqValidationRejectsFragmentsAndCombinesMultiLineQuestions() {
        assertThat(PyqAnalyzerAi.isValidCompleteQuestion("serious harm to the passengers...")).isFalse();
        assertThat(PyqAnalyzerAi.isValidCompleteQuestion("System is released.")).isFalse();
        assertThat(PyqAnalyzerAi.isValidCompleteQuestion("Metadata archive...")).isFalse();
        assertThat(PyqAnalyzerAi.isValidCompleteQuestion(
                "Explain dynamic programming with memoization and contrast it with greedy algorithms.")).isTrue();

        String cleaned = PdfTextExtractor.cleanExtractedPageText("Page 1 of 4\ncompu-\ntation model\n1\n");
        assertThat(cleaned).isEqualTo("computation model");

        PyqAnalyzerAi parser = new PyqAnalyzerAi(null, null, null);
        DocumentPage page = new DocumentPage(UUID.randomUUID(), 1, String.join("\n", List.of(
                "Roll No. 12345  Max. Marks: 100",
                "Section A",
                "Q1(a) Explain Bellman-Ford shortest path algorithm and trace its time",
                "complexity on a sparse directed graph. [8 Marks]",
                "serious harm to the passengers...",
                "System is released.",
                "Page 1"
        )));
        var extracted = parser.heuristicExtract(List.of(page), List.of("Bellman-Ford Shortest Path"));
        assertThat(extracted).hasSize(1);
        assertThat(extracted.get(0).questionNumber()).isEqualTo("1(a)");
        assertThat(extracted.get(0).sectionLabel()).isEqualTo("Section A");
        assertThat(extracted.get(0).marks()).isEqualTo(8);
        assertThat(extracted.get(0).questionText()).contains("Bellman-Ford shortest path algorithm");
        assertThat(extracted.get(0).questionText()).contains("time complexity");
    }
}
