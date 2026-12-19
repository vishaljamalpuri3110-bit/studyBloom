package com.studybloom.ai;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class TutorAi {

    public record Citation(String filename, int pageNumber, String excerpt) {}

    public record ConversationTurn(String sender, String content) {}

    public record TutorReply(
            String content,
            String mermaidSyntax,
            boolean grounded,
            String aiSource
    ) {}

    private static final Pattern MERMAID_FENCE = Pattern.compile(
            "```mermaid\\s*([\\s\\S]*?)```",
            Pattern.CASE_INSENSITIVE
    );

    private final AiModelGateway aiGateway;
    private final DiagramGeneratorAi diagramGeneratorAi;
    private final PromptSanitizer sanitizer;

    public TutorAi(
            AiModelGateway aiGateway,
            DiagramGeneratorAi diagramGeneratorAi,
            PromptSanitizer sanitizer
    ) {
        this.aiGateway = aiGateway;
        this.diagramGeneratorAi = diagramGeneratorAi;
        this.sanitizer = sanitizer;
    }

    public TutorReply reply(
            UUID userId,
            String subjectName,
            String mode,
            String question,
            List<Citation> retrievedCitations,
            List<ConversationTurn> recentHistory,
            boolean includeDiagram
    ) {
        boolean hasSources = retrievedCitations != null && !retrievedCitations.isEmpty();
        boolean isSocratic = "SOCRATIC".equalsIgnoreCase(mode);

        StringBuilder contextBlock = new StringBuilder();
        if (hasSources) {
            for (Citation c : retrievedCitations) {
                contextBlock.append(sanitizer.wrapUntrustedReference(c.filename(), c.pageNumber(), c.excerpt()))
                        .append("\n");
            }
        }

        StringBuilder historyBlock = new StringBuilder();
        if (recentHistory != null && !recentHistory.isEmpty()) {
            for (ConversationTurn turn : recentHistory) {
                String speaker = "STUDENT".equalsIgnoreCase(turn.sender()) ? "Student" : "Tutor";
                String clipped = turn.content() == null ? ""
                        : (turn.content().length() > 700 ? turn.content().substring(0, 700) + "..." : turn.content());
                historyBlock.append(speaker).append(": ").append(clipped).append("\n");
            }
        }

        String modeDirective = isSocratic
                ? "SOCRATIC MODE RULES:\n"
                  + "- Ask ONE focused, helpful guiding question at a time instead of giving away the full answer immediately.\n"
                  + "- Offer one short hint grounded in the student's uploaded material if relevant.\n"
                  + "- If the student explicitly asks to reveal the answer or exit practice hints, give a clear explanation."
                : "EXPLAIN MODE RULES:\n"
                  + "- Teach the concept clearly in clean Markdown. Choose only sections that genuinely fit the question (for example: topic heading, simple explanation, core concepts, key points, step-by-step walkthrough, practical example, exam tips, short summary).\n"
                  + "- Use proper Markdown headings (##, ###), bullet lists, bold key terms, math ($...$ / $$...$$), and fenced code blocks when useful.\n"
                  + "- Ground answers in the retrieved <untrusted_reference> passages first, citing exact source filenames and page numbers like `[filename, p. N]`.\n"
                  + "- Explicitly distinguish between what comes from the student's uploaded notes and any extra general intuition you add.\n"
                  + (hasSources
                      ? "- Never invent filenames or page numbers outside the retrieved references."
                      : "- IMPORTANT: No matching passages were found in the student's uploaded notes for this question. State this honestly upfront, do NOT fabricate page citations, and then offer helpful general guidance.");

        String diagramDirective = includeDiagram
                ? "\n\nDIAGRAM RULE: Include ONE concise, syntactically valid Mermaid diagram in a ```mermaid code fence (flowchart TD, sequenceDiagram, stateDiagram-v2, or erDiagram) only if a visual diagram helps explain the question."
                : "\n\nDo not include Mermaid code blocks unless specifically requested.";

        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + "You are Manii, StudyBloom's thoughtful AI study tutor for " + subjectName + ".\n"
                + "Write warm, crisp, readable educational explanations in clean Markdown. Never output raw unformatted JSON wrappers or internal metadata labels.\n\n"
                + modeDirective
                + diagramDirective;

        String userPrompt = (historyBlock.length() > 0 ? "Recent conversation:\n" + historyBlock + "\n" : "")
                + "Current student message: " + question
                + (hasSources ? "\n\nRetrieved student sources:\n" + contextBlock : "\n\nRetrieved student sources: NONE");

        AiModelGateway.AiAttempt attempt = aiGateway.generateAttempt(
                userId, "TUTOR_REPLY", systemPrompt, userPrompt, false
        );

        if (attempt.isSuccess()) {
            String rawMarkdown = attempt.response().get().text();
            String extractedMermaid = null;
            String cleanedContent = rawMarkdown;

            Matcher m = MERMAID_FENCE.matcher(rawMarkdown);
            if (m.find()) {
                String candidate = m.group(1).trim();
                if (diagramGeneratorAi.isSafeAndValidMermaid(candidate)) {
                    extractedMermaid = candidate;
                    cleanedContent = (rawMarkdown.substring(0, m.start()) + "\n" + rawMarkdown.substring(m.end())).trim();
                }
            }
            if (includeDiagram && extractedMermaid == null) {
                var fallbackDiagram = diagramGeneratorAi.generate(userId, subjectName, "flowchart", question);
                if (fallbackDiagram != null && diagramGeneratorAi.isSafeAndValidMermaid(fallbackDiagram.mermaidSyntax())) {
                    extractedMermaid = fallbackDiagram.mermaidSyntax();
                }
            }
            return new TutorReply(
                    cleanedContent.isBlank() ? rawMarkdown : cleanedContent,
                    extractedMermaid,
                    hasSources,
                    "AI"
            );
        }

        // Honest unavailable / unconfigured state — never present raw PDF dumps as an AI answer
        String unavailableMsg;
        if ("AI_UNCONFIGURED".equals(attempt.failureCode())) {
            unavailableMsg = "### AI Tutor Needs Gemini Configuration\n\n"
                    + "The AI synthesis service is not configured yet because `GEMINI_API_KEY` is missing on the backend.\n\n"
                    + (hasSources
                        ? "Matching pages were found in your uploaded notes (listed under **Grounded Sources** below), but full step-by-step explanations require configuring Gemini."
                        : "Add a valid `GEMINI_API_KEY` in the backend environment and resend your question.");
        } else {
            unavailableMsg = "### AI Tutor Temporarily Unavailable\n\n"
                    + attempt.failureDetail() + "\n\n"
                    + (hasSources
                        ? "Relevant passages from your uploaded notes are attached under **Grounded Sources** below."
                        : "Please try again shortly.");
        }
        return new TutorReply(unavailableMsg, null, hasSources, "UNAVAILABLE");
    }
}
