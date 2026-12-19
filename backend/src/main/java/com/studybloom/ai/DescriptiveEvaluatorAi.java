package com.studybloom.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class DescriptiveEvaluatorAi {

    public record EvaluationFeedback(
            int scoreOutOf10,
            List<String> pointsCovered,
            List<String> missingPoints,
            List<String> incorrectConcepts,
            String suggestedImprovement,
            String modelAnswer,
            String aiSource
    ) {}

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
        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + "You are a constructive university examiner. Evaluate the student's written answer against the question, "
                + "optional rubric, and syllabus context. Return strict JSON:\n"
                + "{ \"scoreOutOf10\": 7, \"pointsCovered\": [\"...\"], \"missingPoints\": [\"...\"], "
                + "\"incorrectConcepts\": [\"...\"], \"suggestedImprovement\": \"...\", \"modelAnswer\": \"...\" }\n"
                + "Be constructive, specific, and fair.";

        String userPrompt = "Topic: " + topicTitle
                + "\nQuestion: " + question
                + "\nRubric: " + (rubric != null && !rubric.isBlank() ? rubric : "Standard conceptual accuracy, depth, and example")
                + "\nStudent answer:\n" + sanitizer.wrapUntrustedBlock("student_answer", studentAnswer)
                + (referenceContext != null && !referenceContext.isBlank()
                    ? "\nSyllabus reference:\n" + sanitizer.wrapUntrustedBlock("syllabus_ref", referenceContext)
                    : "");

        Optional<AiModelGateway.AiResponse> resp = aiGateway.generate(
                userId, "EXAMINER_EVALUATE", systemPrompt, userPrompt, true
        );
        if (resp.isPresent()) {
            try {
                var root = objectMapper.readTree(stripFences(resp.get().text()));
                int score = Math.max(0, Math.min(10, root.path("scoreOutOf10").asInt(5)));
                return new EvaluationFeedback(
                        score,
                        readList(root.path("pointsCovered")),
                        readList(root.path("missingPoints")),
                        readList(root.path("incorrectConcepts")),
                        root.path("suggestedImprovement").asText("Add a concrete worked example and state assumptions clearly."),
                        root.path("modelAnswer").asText(""),
                        resp.get().provider()
                );
            } catch (Exception ignored) {
                // Fall back cleanly
            }
        }

        int wordCount = studentAnswer.trim().split("\\s+").length;
        int heuristicScore = Math.max(2, Math.min(7, wordCount / 12 + 2));
        return new EvaluationFeedback(
                heuristicScore,
                List.of("Attempted answer covering " + wordCount + " words on " + topicTitle),
                List.of("Include formal definition, step-by-step reasoning, and an explicit example (offline heuristic feedback — configure GEMINI_API_KEY for full semantic grading)."),
                List.of(),
                "Structure your answer as: (1) Definition, (2) Mechanism/Formula, (3) Worked Example, (4) Edge Cases.",
                "A complete answer for '" + question + "' defines the key terms in " + topicTitle
                        + ", walks through the core steps clearly, and validates assumptions with an example.",
                "FALLBACK"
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
