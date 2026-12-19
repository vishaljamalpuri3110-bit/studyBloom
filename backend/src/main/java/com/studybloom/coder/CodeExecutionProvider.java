package com.studybloom.coder;

import java.util.List;

public interface CodeExecutionProvider {

    record RuntimeLanguage(String key, String label, String jdoodleLanguage, String versionIndex, String monacoLanguage) {}

    record ExecutionRequest(String languageKey, String sourceCode, String stdin) {}

    record ExecutionResult(
            boolean executed,
            boolean timedOut,
            boolean creditExhausted,
            String statusMessage,
            String output,
            String errorOutput,
            String cpuTimeSec,
            String memoryKb
    ) {}

    default boolean isConfigured() {
        return true;
    }

    List<RuntimeLanguage> supportedLanguages();

    ExecutionResult execute(ExecutionRequest request);
}
