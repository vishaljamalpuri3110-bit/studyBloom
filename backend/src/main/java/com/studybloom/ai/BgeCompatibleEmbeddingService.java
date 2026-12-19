package com.studybloom.ai;

import com.studybloom.common.AppProperties;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Deterministic 384-dimensional feature-hashing embedding implementation matching
 * BGE-small-en-v1.5 vector dimensions so local semantic search works cleanly without
 * requiring an external GPU server, while remaining replaceable via {@link EmbeddingProvider}.
 */
@Service
public class BgeCompatibleEmbeddingService implements EmbeddingProvider {

    private final int dim;

    public BgeCompatibleEmbeddingService(AppProperties properties) {
        int configured = properties.ai() != null && properties.ai().embeddingDimension() > 0
                ? properties.ai().embeddingDimension()
                : 384;
        this.dim = configured;
    }

    @Override
    public int dimension() {
        return dim;
    }

    @Override
    public String modelName() {
        return "bge-small-en-v1.5-compatible";
    }

    @Override
    public float[] embed(String text) {
        float[] vec = new float[dim];
        if (text == null || text.isBlank()) {
            return vec;
        }

        String normalized = text.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (normalized.isEmpty()) {
            return vec;
        }

        String[] tokens = normalized.split(" ");
        for (int i = 0; i < tokens.length; i++) {
            String tok = tokens[i];
            addFeature(vec, tok, 1.0f);
            if (i + 1 < tokens.length) {
                addFeature(vec, tok + "_" + tokens[i + 1], 0.7f);
            }
            if (tok.length() >= 4) {
                for (int j = 0; j <= tok.length() - 3; j++) {
                    addFeature(vec, tok.substring(j, j + 3), 0.25f);
                }
            }
        }

        double normSq = 0.0;
        for (float v : vec) {
            normSq += (double) v * v;
        }
        if (normSq > 0.0) {
            float invNorm = (float) (1.0 / Math.sqrt(normSq));
            for (int i = 0; i < vec.length; i++) {
                vec[i] *= invNorm;
            }
        }
        return vec;
    }

    private void addFeature(float[] vec, String feature, float weight) {
        byte[] bytes = feature.getBytes(StandardCharsets.UTF_8);
        int h1 = fnv1a32(bytes);
        int h2 = fnv1a32Rev(bytes);
        int idx = Math.floorMod(h1, dim);
        float sign = (h2 & 1) == 0 ? 1.0f : -1.0f;
        vec[idx] += sign * weight;
    }

    private static int fnv1a32(byte[] data) {
        int hash = 0x811c9dc5;
        for (byte b : data) {
            hash ^= (b & 0xff);
            hash *= 0x01000193;
        }
        return hash;
    }

    private static int fnv1a32Rev(byte[] data) {
        int hash = 0x811c9dc5;
        for (int i = data.length - 1; i >= 0; i--) {
            hash ^= (data[i] & 0xff);
            hash *= 0x01000193;
        }
        return hash;
    }
}
