package com.studybloom.documents;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class DocumentChunker {

    private static final int CHUNK_SIZE = 1400;
    private static final int OVERLAP = 220;

    public record TextChunk(int pageNumber, int chunkIndex, String text) {}

    public List<TextChunk> chunkPages(List<PdfTextExtractor.ExtractedPage> pages) {
        List<TextChunk> result = new ArrayList<>();
        int index = 0;

        for (PdfTextExtractor.ExtractedPage page : pages) {
            String text = page.text();
            if (text == null || text.isBlank()) {
                continue;
            }
            // Join wrapped single line-breaks inside prose with a space while keeping paragraph breaks
            String normalized = text.replaceAll("(?<!\\n)\\n(?!\\n)", " ")
                    .replaceAll("[ \\t]+", " ")
                    .replaceAll(" \\n", "\n")
                    .replaceAll("\\n ", "\n")
                    .trim();
            if (normalized.length() <= CHUNK_SIZE) {
                result.add(new TextChunk(page.pageNumber(), index++, normalized));
                continue;
            }

            int start = 0;
            while (start < normalized.length()) {
                int end = Math.min(normalized.length(), start + CHUNK_SIZE);
                if (end < normalized.length()) {
                    int sentenceBreak = Math.max(
                            normalized.lastIndexOf(". ", end),
                            normalized.lastIndexOf("\n", end)
                    );
                    if (sentenceBreak > start + 400) {
                        end = sentenceBreak + 1;
                    } else {
                        int space = normalized.lastIndexOf(' ', end);
                        if (space > start + 250) {
                            end = space;
                        }
                    }
                }
                String slice = normalized.substring(start, end).trim();
                if (!slice.isEmpty()) {
                    result.add(new TextChunk(page.pageNumber(), index++, slice));
                }
                if (end >= normalized.length()) {
                    break;
                }
                start = Math.max(end - OVERLAP, start + 1);
                if (start < normalized.length() && start > 0 && normalized.charAt(start - 1) != ' ') {
                    int nextSpace = normalized.indexOf(' ', start);
                    if (nextSpace > 0 && nextSpace < end - 50) {
                        start = nextSpace + 1;
                    }
                }
            }
        }
        return result;
    }
}
