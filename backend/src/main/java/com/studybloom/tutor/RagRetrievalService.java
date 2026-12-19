package com.studybloom.tutor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.ai.EmbeddingProvider;
import com.studybloom.ai.TutorAi;
import com.studybloom.common.AppProperties;
import com.studybloom.documents.DocumentChunk;
import com.studybloom.documents.DocumentChunkRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class RagRetrievalService {

    private record ScoredChunk(DocumentChunk chunk, double score) {}

    private final DocumentChunkRepository chunkRepository;
    private final EmbeddingProvider embeddingProvider;
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;

    public RagRetrievalService(
            DocumentChunkRepository chunkRepository,
            EmbeddingProvider embeddingProvider,
            AppProperties appProperties,
            ObjectMapper objectMapper
    ) {
        this.chunkRepository = chunkRepository;
        this.embeddingProvider = embeddingProvider;
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
    }

    /**
     * Strictly retrieves chunks owned by {@code studentId} and scoped to {@code subjectId}.
     * Never leaks chunks across students.
     */
    public List<TutorAi.Citation> retrieveRelevant(UUID studentId, UUID subjectId, String query) {
        return retrieveWithClip(studentId, subjectId, query, 360, false);
    }

    /**
     * Retrieves fuller multi-chunk context (up to 1200 chars per chunk) for grounded AI synthesis.
     */
    public List<TutorAi.Citation> retrieveRichContext(UUID studentId, UUID subjectId, String query) {
        return retrieveWithClip(studentId, subjectId, query, 1200, true);
    }

    private List<TutorAi.Citation> retrieveWithClip(
            UUID studentId,
            UUID subjectId,
            String query,
            int maxExcerptLength,
            boolean generousTopK
    ) {
        List<DocumentChunk> ownedChunks = chunkRepository.findByUserIdAndSubjectId(studentId, subjectId);
        if (ownedChunks.isEmpty() || query == null || query.isBlank()) {
            return List.of();
        }

        int configuredK = appProperties.ai() != null && appProperties.ai().ragTopK() > 0
                ? appProperties.ai().ragTopK()
                : 6;
        int topK = generousTopK ? Math.max(configuredK, 6) : Math.max(configuredK, 5);
        double minSim = appProperties.ai() != null && appProperties.ai().ragMinSimilarity() > 0
                ? appProperties.ai().ragMinSimilarity()
                : 0.25;

        float[] queryVec = embeddingProvider.embed(query);
        String[] queryTerms = query.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ")
                .split("\\s+");

        List<ScoredChunk> scored = new ArrayList<>(ownedChunks.size());
        for (DocumentChunk chunk : ownedChunks) {
            double cos = cosineSimilarity(queryVec, parseEmbedding(chunk.getEmbeddingJson()));
            double lexical = lexicalBoost(chunk.getChunkText(), queryTerms);
            double combined = Math.min(1.0, cos * 0.65 + lexical * 0.45);
            if (combined >= Math.min(minSim, 0.18) || lexical >= 0.34) {
                scored.add(new ScoredChunk(chunk, combined));
            }
        }

        // If the student asked a broad follow-up ("explain simply", "summarize notes") and has uploaded notes,
        // still return initial chunks from their subject only if query explicitly asks about notes/summary.
        if (scored.isEmpty() && isBroadNotesQuery(query)) {
            ownedChunks.stream()
                    .limit(Math.min(4, topK))
                    .forEach(c -> scored.add(new ScoredChunk(c, 0.20)));
        }

        return scored.stream()
                .sorted(Comparator.comparingDouble(ScoredChunk::score).reversed())
                .limit(topK)
                .map(sc -> new TutorAi.Citation(
                        sc.chunk().getFilename(),
                        sc.chunk().getPageNumber(),
                        clipAtWord(sc.chunk().getChunkText(), maxExcerptLength)
                ))
                .toList();
    }

    private static boolean isBroadNotesQuery(String query) {
        String lower = query.toLowerCase(Locale.ROOT);
        return lower.contains("note") || lower.contains("pdf") || lower.contains("syllabus")
                || lower.contains("summarize") || lower.contains("summary") || lower.contains("overview")
                || lower.contains("simpler") || lower.contains("example");
    }

    private double lexicalBoost(String text, String[] terms) {
        if (text == null || terms.length == 0) return 0.0;
        String lower = text.toLowerCase(Locale.ROOT);
        int matches = 0;
        int eligible = 0;
        for (String t : terms) {
            if (t.length() < 3) continue;
            eligible++;
            if (lower.contains(t)) matches++;
        }
        return eligible == 0 ? 0.0 : (double) matches / eligible;
    }

    private float[] parseEmbedding(String json) {
        try {
            return objectMapper.readValue(json, float[].class);
        } catch (Exception ex) {
            return new float[0];
        }
    }

    private static double cosineSimilarity(float[] a, float[] b) {
        if (a.length == 0 || b.length == 0 || a.length != b.length) return 0.0;
        double dot = 0.0, normA = 0.0, normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += (double) a[i] * b[i];
            normA += (double) a[i] * a[i];
            normB += (double) b[i] * b[i];
        }
        if (normA == 0.0 || normB == 0.0) return 0.0;
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    private static String clipAtWord(String text, int max) {
        if (text == null) return "";
        String clean = text.replaceAll("[ \\t]+", " ").trim();
        if (clean.length() <= max) return clean;
        int space = clean.lastIndexOf(' ', max);
        int cut = space > max / 2 ? space : max;
        return clean.substring(0, cut).trim() + "...";
    }
}
