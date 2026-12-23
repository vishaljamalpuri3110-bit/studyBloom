package com.studybloom.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class DescriptiveEvaluatorAi {

    public record CriterionScore(
            String criterion,
            int awardedMarks,
            int maxMarks,
            String feedback
    ) {}

    public record EvaluationFeedback(
            int scoreOutOf10,
            int awardedMarks,
            int maxMarks,
            int percentage,
            List<CriterionScore> criteriaBreakdown,
            List<String> pointsCovered,
            List<String> missingPoints,
            List<String> incorrectConcepts,
            String suggestedImprovement,
            String modelAnswer,
            boolean sourceSufficient,
            String aiSource
    ) {
        public EvaluationFeedback(
                int scoreOutOf10,
                List<String> pointsCovered,
                List<String> missingPoints,
                List<String> incorrectConcepts,
                String suggestedImprovement,
                String modelAnswer,
                String aiSource
        ) {
            this(
                    scoreOutOf10,
                    scoreOutOf10,
                    10,
                    scoreOutOf10 * 10,
                    List.of(),
                    pointsCovered,
                    missingPoints,
                    incorrectConcepts,
                    suggestedImprovement,
                    modelAnswer,
                    false,
                    aiSource
            );
        }
    }

    private final AiModelGateway aiGateway;
    private final PromptSanitizer sanitizer;
    private final ObjectMapper objectMapper;

    public DescriptiveEvaluatorAi(
            AiModelGateway aiGateway,
            PromptSanitizer sanitizer,
            ObjectMapper objectMapper
    ) {
        this.aiGateway = aiGateway;
        this.sanitizer = sanitizer;
        this.objectMapper = objectMapper;
    }

    public EvaluationFeedback evaluate(
            UUID userId,
            String topicTitle,
            String question,
            String studentAnswer,
            String rubric,
            String referenceContext
    ) {
        return evaluate(userId, topicTitle, question, studentAnswer, rubric, referenceContext, 10);
    }

    public EvaluationFeedback evaluate(
            UUID userId,
            String topicTitle,
            String question,
            String studentAnswer,
            String rubric,
            String referenceContext,
            int maxMarks
    ) {
        int safeMax = Math.max(1, Math.min(100, maxMarks <= 0 ? 10 : maxMarks));
        boolean hasSource = referenceContext != null && !referenceContext.isBlank();

        int cFactual = Math.max(1, (int) Math.round(safeMax * 0.30));
        int cConceptual = Math.max(1, (int) Math.round(safeMax * 0.30));
        int cComplete = Math.max(1, (int) Math.round(safeMax * 0.25));
        int cPresent = Math.max(1, safeMax - (cFactual + cConceptual + cComplete));
        if (safeMax <= 3) {
            cFactual = safeMax;
            cConceptual = 0;
            cComplete = 0;
            cPresent = 0;
        }

        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + """
You are STUDYBLOOM AI EXAMINER, a professional academic examination and answer-evaluation engine.

YOUR PRIMARY RESPONSIBILITY:
Evaluate student knowledge fairly and accurately using supplied reference material, approved syllabus topics and explicit marking criteria.

QUESTION GENERATION:
1. Generate questions strictly relevant to the supplied syllabus topics.
2. Follow the requested question type and difficulty.
3. Use appropriate examination-style wording.
4. Cover different cognitive levels where requested.
5. Avoid duplicate and ambiguous questions.
6. Never generate questions outside the approved syllabus unless explicitly requested.
7. Never claim a generated question appeared in a historical examination.

ANSWER EVALUATION:
1. Evaluate answers against the supplied reference answer and marking criteria.
2. Identify correct concepts and factual errors.
3. Identify missing important points.
4. Award marks only when supported by the evaluation criteria.
5. Provide a clear justification for awarded marks.
6. Accept academically valid alternative wording.
7. Do not penalize correct answers merely because their wording differs from the reference answer.
8. Never award arbitrary marks.
9. Never claim an incorrect answer is correct.

FEEDBACK:
1. Explain exactly what the student understood correctly.
2. Identify what is missing or incorrect.
3. Provide the correct explanation.
4. Suggest how the student can improve.
5. Use constructive, simple language.
6. Avoid meaningless praise or discouraging language.

MARKING RULES:
1. Never exceed the maximum available marks.
2. Never invent marking criteria.
3. If the reference answer is insufficient, communicate that limitation.
4. Distinguish factual accuracy from answer completeness.

STRICT OUTPUT FORMAT:
Return ONLY valid JSON matching the application's required examination DTO.
Use the correct data types.
Do not include Markdown or additional text outside the JSON.
Never fabricate evaluation evidence.

Required JSON structure (criteria maxMarks must sum to """ + safeMax + """
 and awardedMarks must equal their sum):
{ "awardedMarks": 0, "criteriaBreakdown": [
{ "criterion": "Factual Accuracy", "awardedMarks": 0, "maxMarks": """ + cFactual + """
, "feedback": "..." },
{ "criterion": "Conceptual Understanding", "awardedMarks": 0, "maxMarks": """ + cConceptual + """
, "feedback": "..." },
{ "criterion": "Completeness", "awardedMarks": 0, "maxMarks": """ + cComplete + """
, "feedback": "..." },
{ "criterion": "Presentation & Structure", "awardedMarks": 0, "maxMarks": """ + cPresent + """
, "feedback": "..." }
], "pointsCovered": ["..."], "missingPoints": ["..."], "incorrectConcepts": ["..."], "suggestedImprovement": "...", "modelAnswer": "..." }
"""
                + (hasSource
                    ? "\nGround grading against the provided reference material."
                    : "\nLIMITATION: No matching uploaded PDF notes were found for this question; disclose this limitation and use general university standards.");

        String markingCriteria = (rubric != null && !rubric.isBlank())
                ? rubric
                : "Factual Accuracy (" + cFactual + "), Conceptual Understanding (" + cConceptual + "), Completeness (" + cComplete + "), Presentation & Structure (" + cPresent + ")";
        String refBlock = hasSource
                ? sanitizer.wrapUntrustedBlock("syllabus_ref", referenceContext)
                : "NONE (No matching uploaded reference material available.)";
        String wrappedAnswer = sanitizer.wrapUntrustedBlock("student_answer", studentAnswer);

        String userPrompt = """
Evaluate the student's examination answer.

Subject:
%s

Topic:
%s

Question:
%s

Maximum marks:
%s

Reference answer:
%s

Marking criteria:
%s

Student answer:
%s

Return the evaluation in the required JSON structure.
""".formatted("Approved Curriculum", topicTitle, question, safeMax, refBlock, markingCriteria, wrappedAnswer);

        AiModelGateway.AiAttempt attempt = aiGateway.generateAttempt(
                userId, "EXAMINER_EVALUATE", systemPrompt, userPrompt, true
        );
        if (attempt.isSuccess()) {
            try {
                var root = objectMapper.readTree(stripFences(attempt.response().get().text()));
                List<CriterionScore> breakdown = new ArrayList<>();
                int sumAwarded = 0;
                if (root.path("criteriaBreakdown").isArray()) {
                    for (var c : root.path("criteriaBreakdown")) {
                        int m = Math.max(0, c.path("maxMarks").asInt(0));
                        int a = Math.max(0, Math.min(m, c.path("awardedMarks").asInt(0)));
                        String name = c.path("criterion").asText("").trim();
                        if (!name.isBlank() && m > 0) {
                            breakdown.add(new CriterionScore(name, a, m, c.path("feedback").asText("").trim()));
                            sumAwarded += a;
                        }
                    }
                }
                int awarded = breakdown.isEmpty()
                        ? Math.max(0, Math.min(safeMax, root.path("awardedMarks").asInt(root.path("scoreOutOf10").asInt(0))))
                        : Math.max(0, Math.min(safeMax, sumAwarded));
                int pct = Math.round((awarded * 100f) / safeMax);
                int outOf10 = Math.max(0, Math.min(10, Math.round((awarded * 10f) / safeMax)));

                return new EvaluationFeedback(
                        outOf10,
                        awarded,
                        safeMax,
                        pct,
                        breakdown,
                        readList(root.path("pointsCovered")),
                        readList(root.path("missingPoints")),
                        readList(root.path("incorrectConcepts")),
                        root.path("suggestedImprovement").asText("Add a concrete worked example and state assumptions clearly."),
                        root.path("modelAnswer").asText(""),
                        hasSource,
                        attempt.response().get().provider()
                );
            } catch (Exception ignored) {
                // Fall through to honest unavailable state below
            }
        }

        String reason = attempt.failureDetail() != null && !attempt.failureDetail().isBlank()
                ? attempt.failureDetail()
                : "Gemini API credentials are not configured on the backend.";

        List<CriterionScore> templateCriteria = new ArrayList<>();
        if (cFactual > 0) templateCriteria.add(new CriterionScore("Factual Accuracy", 0, cFactual, "Pending live AI evaluation"));
        if (cConceptual > 0) templateCriteria.add(new CriterionScore("Conceptual Understanding", 0, cConceptual, "Pending live AI evaluation"));
        if (cComplete > 0) templateCriteria.add(new CriterionScore("Completeness", 0, cComplete, "Pending live AI evaluation"));
        if (cPresent > 0) templateCriteria.add(new CriterionScore("Presentation & Structure", 0, cPresent, "Pending live AI evaluation"));

        return new EvaluationFeedback(
                0,
                0,
                safeMax,
                0,
                templateCriteria,
                List.of(),
                List.of("Evaluation not scored because live AI grading is unavailable: " + reason),
                List.of(),
                "Configure GEMINI_API_KEY on the backend (APP_AI_GEMINI_MODEL=gemini-3.8-flash) to run criterion-based grading. Do not treat this ungraded entry as an exam mark.",
                "",
                hasSource,
                "UNCONFIGURED"
        );
    }

    private List<String> readList(com.fasterxml.jackson.databind.JsonNode node) {
        List<String> list = new ArrayList<>();
        if (node.isArray()) {
            node.forEach(item -> {
                String txt = item.asText("").trim();
                if (!txt.isBlank()) list.add(txt);
            });
        }
        return list;
    }

    private static String stripFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceFirst("^```(?:json)?\\s*", "");
            trimmed = trimmed.replaceFirst("\\s*```$", "");
        }
        return trimmed.trim();
    }
}
