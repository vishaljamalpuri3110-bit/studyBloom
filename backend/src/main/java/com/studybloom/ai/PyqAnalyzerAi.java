package com.studybloom.ai;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.documents.DocumentPage;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class PyqAnalyzerAi {

    public record ExtractedPyq(
            String questionNumber,
            String sectionLabel,
            String questionText,
            String matchedTopicTitle,
            int pageNumber,
            int marks,
            int difficulty,
            String confidence
    ) {}

    public record PyqAnalysisResult(List<ExtractedPyq> questions, String aiSource) {}

    private static final Pattern QUESTION_START = Pattern.compile(
            "^(?:Q(?:uestion)?\\.?\\s*(\\d+(?:\\s*\\([a-z0-9]+\\))?)|(\\d+(?:\\.[a-z0-9]+)?|\\d+\\s*\\([a-z0-9]+\\))[.)]|\\(([a-z]|[ivx]+)\\))\\s+(.+)$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SECTION_HEADING = Pattern.compile(
            "^(?:section|part|unit|module)\\s*[-–:]?\\s*([A-Z0-9IVX]+(?:\\s*[:\\-]\\s*.*)?)$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern MARKS_PATTERN = Pattern.compile(
            "(?:\\[|\\()\\s*(\\d{1,2})(?:\\s*\\+\\s*(\\d{1,2}))?\\s*(?:marks?|m)?\\s*(?:\\]|\\))\\s*$|\\b(\\d{1,2})\\s*marks?\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern QUESTION_CUE_VERBS = Pattern.compile(
            "\\b(explain|define|derive|compare|contrast|differentiate|distinguish|what|why|how|which|when|where|who|list|enumerate|state|prove|show that|find|calculate|compute|solve|evaluate|discuss|design|implement|write|sketch|draw|illustrate|justify|analyze|analyse|outline|describe|determine)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern BOILERPLATE_HEADER = Pattern.compile(
            "(?i)^(?:roll\\s*no\\.?|seat\\s*no\\.?|prn|max\\.?\\s*marks|total\\s*marks|time\\s*[:\\-]|duration|instructions\\s*to\\s*candidates|attempt\\s*any|all\\s*questions\\s*are\\s*compulsory|p\\.t\\.o\\.?|end\\s*of\\s*(?:question\\s*)?paper|university|semester|examination|printed\\s*pages|course\\s*code).*"
    );

    private final AiModelGateway aiGateway;
    private final PromptSanitizer sanitizer;
    private final ObjectMapper objectMapper;

    public PyqAnalyzerAi(AiModelGateway aiGateway, PromptSanitizer sanitizer, ObjectMapper objectMapper) {
        this.aiGateway = aiGateway;
        this.sanitizer = sanitizer;
        this.objectMapper = objectMapper;
    }

    public PyqAnalysisResult extractAndClassify(
            UUID userId,
            String filename,
            List<DocumentPage> pages,
            List<String> syllabusTopicTitles
    ) {
        StringBuilder refs = new StringBuilder();
        int limit = Math.min(pages.size(), 12);
        for (int i = 0; i < limit; i++) {
            DocumentPage p = pages.get(i);
            String cleaned = cleanExamPage(p.getExtractedText());
            if (!cleaned.isBlank()) {
                String clipped = cleaned.length() > 3000 ? cleaned.substring(0, 3000) : cleaned;
                refs.append(sanitizer.wrapUntrustedReference(filename, p.getPageNumber(), clipped)).append("\n");
            }
        }

        String systemPrompt = PromptSanitizer.antiInjectionSystemRule() + "\n\n"
                + "You are an academic exam-paper parser. Extract ONLY complete exam questions (including multi-line prose and subparts like (a), (b)) from the uploaded question paper.\n"
                + "STRICT RULES:\n"
                + "1. Combine multi-line fragments belonging to the same question into one complete, readable question.\n"
                + "2. Preserve question numbering (questionNumber, e.g. 'Q1(a)'), section/unit label (sectionLabel, e.g. 'Section A'), marks (integer), and source pageNumber.\n"
                + "3. IGNORE page headers, footers, roll-number boxes, exam instructions, standalone headings, table noise, and incomplete mid-sentence fragments.\n"
                + "4. Do NOT treat explanatory textbook paragraphs as exam questions.\n"
                + "5. Map each question to the closest title from the provided syllabus topics list (exact title if clear), and set confidence to 'HIGH', 'MEDIUM', or 'LOW'. If no topic fits confidently, leave matchedTopicTitle empty and set confidence to 'LOW'.\n"
                + "Return ONLY a JSON array: "
                + "[ { \"questionNumber\": \"Q1\", \"sectionLabel\": \"Section A\", \"questionText\": \"...\", "
                + "\"matchedTopicTitle\": \"...\", \"pageNumber\": 1, \"marks\": 5, \"difficulty\": 2, \"confidence\": \"HIGH\" } ]";

        String userPrompt = "Approved syllabus topics: " + (syllabusTopicTitles.isEmpty() ? "NONE" : String.join(" | ", syllabusTopicTitles))
                + "\n\nQuestion paper pages:\n" + refs;

        Optional<AiModelGateway.AiResponse> resp = aiGateway.generate(
                userId, "PYQ_ANALYZE", systemPrompt, userPrompt, true
        );
        if (resp.isPresent()) {
            try {
                List<ExtractedPyq> parsed = objectMapper.readValue(
                        stripFences(resp.get().text()), new TypeReference<>() {}
                );
                Set<String> seenNorm = new LinkedHashSet<>();
                List<ExtractedPyq> clean = new ArrayList<>();
                for (ExtractedPyq q : parsed) {
                    if (q == null || q.questionText() == null) continue;
                    String text = cleanQuestionText(q.questionText());
                    if (!isValidCompleteQuestion(text)) continue;
                    String key = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
                    if (!seenNorm.add(key)) continue;

                    String topic = q.matchedTopicTitle() != null ? q.matchedTopicTitle().trim() : "";
                    String conf = normalizeConfidence(q.confidence(), topic);
                    clean.add(new ExtractedPyq(
                            q.questionNumber() != null ? clip(q.questionNumber().trim(), 30) : "",
                            q.sectionLabel() != null ? clip(q.sectionLabel().trim(), 110) : "",
                            text,
                            topic,
                            Math.max(1, q.pageNumber()),
                            Math.max(1, Math.min(100, q.marks() <= 0 ? 5 : q.marks())),
                            Math.max(1, Math.min(3, q.difficulty() <= 0 ? 2 : q.difficulty())),
                            conf
                    ));
                    if (clean.size() >= 45) break;
                }
                if (!clean.isEmpty()) {
                    return new PyqAnalysisResult(clean, resp.get().provider());
                }
            } catch (Exception ignored) {
                // Fall back to structured multi-line parser
            }
        }

        return new PyqAnalysisResult(heuristicExtract(pages, syllabusTopicTitles), "HEURISTIC_FALLBACK");
    }

    public List<ExtractedPyq> heuristicExtract(List<DocumentPage> pages, List<String> topicTitles) {
        List<ExtractedPyq> found = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        String currentSection = "";

        for (DocumentPage page : pages) {
            String cleaned = cleanExamPage(page.getExtractedText());
            if (cleaned.isBlank()) continue;

            String[] lines = cleaned.split("\\R");
            String currentNum = "";
            StringBuilder currentBuf = new StringBuilder();

            for (String rawLine : lines) {
                String line = rawLine.replaceAll("\\s+", " ").trim();
                if (line.isEmpty() || BOILERPLATE_HEADER.matcher(line).matches()) {
                    continue;
                }

                Matcher secM = SECTION_HEADING.matcher(line);
                if (secM.matches() && line.length() < 80) {
                    flushQuestion(found, seen, currentNum, currentSection, currentBuf, page.getPageNumber(), topicTitles);
                    currentNum = "";
                    currentSection = line;
                    continue;
                }

                Matcher qM = QUESTION_START.matcher(line);
                if (qM.matches()) {
                    flushQuestion(found, seen, currentNum, currentSection, currentBuf, page.getPageNumber(), topicTitles);
                    currentNum = extractNumberToken(qM);
                    String body = qM.group(4) != null ? qM.group(4).trim() : line;
                    currentBuf.append(body);
                    if (found.size() >= 35) return found;
                } else if (currentBuf.length() > 0) {
                    // Combine wrapped continuation lines belonging to the active question
                    if (currentBuf.length() < 1200) {
                        currentBuf.append(' ').append(line);
                    }
                    if (line.endsWith("?") || MARKS_PATTERN.matcher(line).find()) {
                        flushQuestion(found, seen, currentNum, currentSection, currentBuf, page.getPageNumber(), topicTitles);
                        currentNum = "";
                        if (found.size() >= 35) return found;
                    }
                } else if (line.endsWith("?") && isValidCompleteQuestion(line)) {
                    // Unnumbered standalone direct question
                    currentBuf.append(line);
                    flushQuestion(found, seen, "", currentSection, currentBuf, page.getPageNumber(), topicTitles);
                    if (found.size() >= 35) return found;
                }
            }
            flushQuestion(found, seen, currentNum, currentSection, currentBuf, page.getPageNumber(), topicTitles);
            if (found.size() >= 35) break;
        }
        return found;
    }

    private void flushQuestion(
            List<ExtractedPyq> out,
            Set<String> seen,
            String questionNumber,
            String sectionLabel,
            StringBuilder buf,
            int pageNumber,
            List<String> topicTitles
    ) {
        if (buf.length() == 0) return;
        String raw = buf.toString().trim();
        buf.setLength(0);

        int marks = extractMarks(raw);
        String stripped = cleanQuestionText(MARKS_PATTERN.matcher(raw).replaceAll("").trim());
        if (!isValidCompleteQuestion(stripped)) {
            return;
        }
        String normKey = stripped.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (!seen.add(normKey)) {
            return;
        }

        TopicMatch match = bestMatchingTopic(stripped, topicTitles);
        String confidence = (match.score >= 2) ? "HIGH" : (match.score == 1 ? "MEDIUM" : "LOW");
        int difficulty = marks >= 8 ? 3 : (marks >= 4 ? 2 : 1);

        out.add(new ExtractedPyq(
                questionNumber,
                sectionLabel,
                stripped,
                match.title,
                pageNumber,
                marks,
                difficulty,
                confidence
        ));
    }

    private static String extractNumberToken(Matcher qM) {
        for (int g = 1; g <= 3; g++) {
            String val = qM.group(g);
            if (val != null && !val.isBlank()) {
                return clip(val.trim(), 24);
            }
        }
        return "";
    }

    private static int extractMarks(String text) {
        Matcher m = MARKS_PATTERN.matcher(text);
        if (m.find()) {
            try {
                if (m.group(1) != null) {
                    int a = Integer.parseInt(m.group(1));
                    int b = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;
                    return Math.max(1, Math.min(100, a + b));
                }
                if (m.group(3) != null) {
                    return Math.max(1, Math.min(100, Integer.parseInt(m.group(3))));
                }
            } catch (NumberFormatException ignored) {
                return 5;
            }
        }
        return 5;
    }

    public static boolean isValidCompleteQuestion(String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.length() < 22 || t.split("\\s+").length < 4) return false;
        if (BOILERPLATE_HEADER.matcher(t).matches()) return false;
        if (t.endsWith("...") || t.endsWith("…")) return false;

        char first = t.charAt(0);
        // Reject fragments beginning mid-sentence with lowercase unless prefixed by numbering or subpart
        if (Character.isLowerCase(first)) return false;

        boolean hasQuestionMark = t.contains("?");
        boolean hasCue = QUESTION_CUE_VERBS.matcher(t).find();
        return hasQuestionMark || hasCue;
    }

    private static String cleanExamPage(String raw) {
        if (raw == null) return "";
        String[] lines = raw.replace("\r\n", "\n").split("\\R");
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            String trimmed = l.replaceAll("[ \\t]+", " ").trim();
            if (trimmed.isEmpty()) continue;
            if (trimmed.matches("(?i)^(?:page\\s*\\d+(?:\\s*(?:of|/)\\s*\\d+)?|\\d{1,3}|[-_=]{3,})$")) continue;
            sb.append(trimmed).append('\n');
        }
        return sb.toString();
    }

    private static String cleanQuestionText(String text) {
        return text.replaceAll("\\s+", " ")
                .replaceAll("^[,;:\\-]+\\s*", "")
                .trim();
    }

    private static String normalizeConfidence(String conf, String topicTitle) {
        if (topicTitle == null || topicTitle.isBlank()) return "LOW";
        if (conf == null) return "MEDIUM";
        String up = conf.trim().toUpperCase(Locale.ROOT);
        if (up.equals("HIGH") || up.equals("MEDIUM") || up.equals("LOW")) return up;
        return "MEDIUM";
    }

    private record TopicMatch(String title, int score) {}

    private TopicMatch bestMatchingTopic(String question, List<String> topicTitles) {
        String lowerQ = question.toLowerCase(Locale.ROOT);
        String best = "";
        int bestHits = 0;
        for (String title : topicTitles) {
            int hits = 0;
            for (String word : title.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
                if (word.length() > 3 && lowerQ.contains(word)) hits++;
            }
            if (hits > bestHits) {
                bestHits = hits;
                best = title;
            }
        }
        return new TopicMatch(best, bestHits);
    }

    private static String stripFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceFirst("^```(?:json)?\\s*", "");
            trimmed = trimmed.replaceFirst("\\s*```$", "");
        }
        return trimmed.trim();
    }

    private static String clip(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
