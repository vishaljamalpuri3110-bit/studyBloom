package com.studybloom.ai;

public interface EmbeddingProvider {
    int dimension();
    float[] embed(String text);
    String modelName();
}
