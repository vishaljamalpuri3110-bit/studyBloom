package com.studybloom.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class VivaAi {

    public record VivaTurnFeedback(
            int scoreOutOf10,
            String feedback,
            String nextQuestion,
            String aiSource
    ) {}

    private final AiModelGateway aiGateway;
    private final PromptSanitizer sanitizer;
    private final ObjectMapper objectMapper;

    public VivaAi(AiModelGateway aiGateway, PromptSanitizer sanitizer, ObjectMapper objectMapper) {
        this.aiGateway = aiGateway;
        this.sanitizer = sanitizer;
        this.objectMapper = objectMapper;
    }

    public String openingQuestion(UUID userId, String topicTitle, String objectives) {
        String systemPrompt = "You are a fair oral viva examiner. Ask one crisp opening viva question for the topic. Return plain text only.";
        String userPrompt = "Topic: " + topicTitle + "\nObjectives: " + (objectives != null ? objectives : "");
        return aiGateway.generate(userId, "VIVA_OPEN", systemPrompt, userPrompt, false)
                .map(AiModelGateway.AiResponse::text)
                .orElse("Explain the core intuition behind " + topicTitle + " and give one concrete application.");
    }

    public VivaTurnFeedback evaluateAndFollowUp(
            UUID userId,
            String topicTitle,
            int round,
            int maxRounds,
            String questionAsked,
            String studentResponse
    ) {
        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + "You are an oral viva examiner. Evaluate the student's response and provide "
                + (round < maxRounds ? "a progressive follow-up probe" : "an empty nextQuestion because the viva is finished")
                + ". Return JSON: { \"scoreOutOf10\": 8, \"feedback\": \"...\", \"nextQuestion\": \"...\" }";

        String userPrompt = "Topic: " + topicTitle
                + "\nRound " + round + " of " + maxRounds
                + "\nQuestion asked: " + questionAsked
                + "\nStudent answer:\n" + sanitizer.wrapUntrustedBlock("viva_answer", studentResponse);

        Optional<AiModelGateway.AiResponse> resp = aiGateway.generate(
                userId, "VIVA_EVALUATE", systemPrompt, userPrompt, true
        );
        if (resp.isPresent()) {
            try {
                var root = objectMapper.readTree(stripFences(resp.get().text()));
                int score = Math.max(0, Math.min(10, root.path("scoreOutOf10").asInt(6)));
                String feedback = root.path("feedback").asText("Clear explanation.");
                String nextQ = round < maxRounds
                        ? root.path("nextQuestion").asText("How does " + topicTitle + " behave under edge-case constraints?")
                        : "";
                return new VivaTurnFeedback(score, feedback, nextQ, resp.get().provider());
            } catch (Exception ignored) {
                // Fall back cleanly
            }
        }

        int words = studentResponse.trim().split("\\s+").length;
        int score = Math.max(3, Math.min(8, words / 8 + 3));
        String nextQ = round < maxRounds
                ? (round == 1
                    ? "What assumptions or time/space trade-offs apply to " + topicTitle + "?"
                    : "Give an example where a naive approach to " + topicTitle + " fails.")
                : "";
        return new VivaTurnFeedback(
                score,
                "Good effort (" + words + " words). Be concise and include concrete edge cases.",
                nextQ,
                "FALLBACK"
        );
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
