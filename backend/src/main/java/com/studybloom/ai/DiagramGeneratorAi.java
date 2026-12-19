package com.studybloom.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class DiagramGeneratorAi {

    public record DiagramResult(
            String diagramType,
            String mermaidSyntax,
            boolean validMermaid,
            String fallbackExplanation,
            List<NodeDetail> nodeDetails,
            String aiSource
    ) {}

    public record NodeDetail(String nodeLabel, String definition, String example) {}

    private static final Set<String> VALID_HEADERS = Set.of(
            "flowchart", "graph", "sequencediagram", "statediagram", "statediagram-v2", "erdiagram", "mindmap"
    );

    private final AiModelGateway aiGateway;
    private final ObjectMapper objectMapper;

    public DiagramGeneratorAi(AiModelGateway aiGateway, ObjectMapper objectMapper) {
        this.aiGateway = aiGateway;
        this.objectMapper = objectMapper;
    }

    public DiagramResult generate(UUID userId, String topicTitle, String diagramType, String referenceContext) {
        String requestedType = normalizeType(diagramType);
        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + "Generate a clean, valid Mermaid diagram and node breakdown as JSON:\n"
                + "{ \"mermaidSyntax\": \"...\", \"fallbackExplanation\": \"...\", "
                + "\"nodeDetails\": [ { \"nodeLabel\": \"...\", \"definition\": \"...\", \"example\": \"...\" } ] }\n"
                + "Mermaid rules: Use valid " + requestedType + " syntax, quote node labels with parentheses/brackets, "
                + "and NEVER include HTML tags (<script>, <div>, onclick, etc.).";

        String userPrompt = "Topic: " + topicTitle + "\nDiagram type: " + requestedType
                + (referenceContext != null && !referenceContext.isBlank() ? "\nContext:\n" + referenceContext : "");

        Optional<AiModelGateway.AiResponse> resp = aiGateway.generate(
                userId, "DIAGRAM_GENERATE", systemPrompt, userPrompt, true
        );

        if (resp.isPresent()) {
            try {
                String json = stripFences(resp.get().text());
                var tree = objectMapper.readTree(json);
                String syntax = tree.path("mermaidSyntax").asText("");
                String fallback = tree.path("fallbackExplanation").asText("Concept overview for " + topicTitle);
                List<NodeDetail> details = new java.util.ArrayList<>();
                if (tree.path("nodeDetails").isArray()) {
                    for (var n : tree.path("nodeDetails")) {
                        details.add(new NodeDetail(
                                n.path("nodeLabel").asText(""),
                                n.path("definition").asText(""),
                                n.path("example").asText("")
                        ));
                    }
                }
                if (isSafeAndValidMermaid(syntax)) {
                    return new DiagramResult(requestedType, syntax.trim(), true, fallback, details, resp.get().provider());
                }
                return new DiagramResult(
                        requestedType,
                        defaultFlowchart(topicTitle),
                        false,
                        fallback,
                        details,
                        resp.get().provider()
                );
            } catch (Exception ignored) {
                // Fall back to deterministic validated diagram below
            }
        }

        return new DiagramResult(
                requestedType,
                defaultFlowchart(topicTitle),
                true,
                "Visual concept flow for " + topicTitle + ": Core Idea → Mechanism → Worked Example → Exam Application.",
                List.of(
                        new NodeDetail("Core Idea", "Fundamental definition and intuition behind " + topicTitle, "Identify inputs, constraints, and goal"),
                        new NodeDetail("Mechanism", "Step-by-step rules or transitions used in " + topicTitle, "Trace one small example by hand"),
                        new NodeDetail("Exam Check", "Common pitfalls and edge cases tested in exams", "Verify boundary conditions")
                ),
                "DETERMINISTIC_FALLBACK"
        );
    }

    public boolean isSafeAndValidMermaid(String syntax) {
        if (syntax == null || syntax.isBlank()) return false;
        String lower = syntax.toLowerCase();
        if (lower.contains("<script") || lower.contains("javascript:") || lower.contains("onerror=") || lower.contains("onclick=")) {
            return false;
        }
        String firstLine = syntax.trim().split("\\R")[0].trim().toLowerCase();
        String firstWord = firstLine.split("\\s+")[0];
        if (!VALID_HEADERS.contains(firstWord)) {
            return false;
        }
        return syntax.trim().lines().count() >= 2;
    }

    private String defaultFlowchart(String topicTitle) {
        String safe = topicTitle.replace("\"", "'").replaceAll("[<>`]", "");
        return "flowchart TD\n"
                + "    A[\"Core Idea: " + safe + "\"] --> B[\"Key Rules & Steps\"]\n"
                + "    B --> C[\"Worked Example\"]\n"
                + "    C --> D[\"Edge Cases & Exam Pitfalls\"]";
    }

    private String normalizeType(String type) {
        if (type == null) return "flowchart";
        return switch (type.toLowerCase()) {
            case "sequence", "sequencediagram" -> "sequenceDiagram";
            case "state", "statediagram", "statediagram-v2" -> "stateDiagram-v2";
            case "er", "erdiagram" -> "erDiagram";
            case "mindmap", "concept" -> "mindmap";
            default -> "flowchart";
        };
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
