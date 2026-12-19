package com.studybloom.documents;

import com.studybloom.common.StudyBloomException;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class YoutubeTranscriptService {

    private static final Pattern VIDEO_ID_PATTERN = Pattern.compile(
            "(?:youtube\\.com/watch\\?v=|youtu\\.be/|youtube\\.com/embed/)([A-Za-z0-9_-]{11})"
    );
    private static final Pattern TIMED_TEXT_TAG = Pattern.compile("<text[^>]*>(.*?)</text>", Pattern.DOTALL);

    private final RestClient restClient;

    public YoutubeTranscriptService() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(8));
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public record TranscriptResult(String videoId, String canonicalUrl, String transcriptText) {}

    public TranscriptResult fetchTranscript(String youtubeUrl) {
        String videoId = extractVideoId(youtubeUrl);
        String canonical = "https://www.youtube.com/watch?v=" + videoId;

        String[] langs = {"en", "en-US", "en-GB"};
        for (String lang : langs) {
            try {
                String xml = restClient.get()
                        .uri("https://video.google.com/timedtext?lang={lang}&v={id}", lang, videoId)
                        .retrieve()
                        .body(String.class);
                String parsed = parseTimedTextXml(xml);
                if (!parsed.isBlank()) {
                    return new TranscriptResult(videoId, canonical, parsed);
                }
            } catch (Exception ignored) {
                // Try next caption track
            }
        }

        throw StudyBloomException.badRequest("TRANSCRIPT_UNAVAILABLE",
                "Public captions/transcript could not be retrieved for this YouTube video. "
                        + "Only videos with accessible public captions are supported, or paste transcript text directly.");
    }

    public String extractVideoId(String url) {
        if (url == null || url.isBlank()) {
            throw StudyBloomException.badRequest("INVALID_YOUTUBE_URL", "Provide a valid YouTube video URL.");
        }
        Matcher m = VIDEO_ID_PATTERN.matcher(url.trim());
        if (!m.find()) {
            throw StudyBloomException.badRequest("INVALID_YOUTUBE_URL",
                    "URL must be a valid youtube.com or youtu.be video link.");
        }
        return m.group(1);
    }

    private String parseTimedTextXml(String xml) {
        if (xml == null || xml.isBlank()) return "";
        StringBuilder sb = new StringBuilder();
        Matcher m = TIMED_TEXT_TAG.matcher(xml);
        while (m.find()) {
            String segment = m.group(1)
                    .replace("&amp;", "&")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&quot;", "\"")
                    .replace("&#39;", "'")
                    .replaceAll("<[^>]+>", "")
                    .trim();
            if (!segment.isEmpty()) {
                sb.append(segment).append(' ');
            }
        }
        return sb.toString().trim();
    }
}
