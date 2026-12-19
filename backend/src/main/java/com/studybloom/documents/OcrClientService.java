package com.studybloom.documents;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.studybloom.common.AppProperties;
import com.studybloom.common.StudyBloomException;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;

@Service
public class OcrClientService {

    private static final long MAX_IMAGE_BYTES = 10L * 1024L * 1024L;

    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public OcrClientService(AppProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public String extractTextFromHandwrittenImage(MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw StudyBloomException.badRequest("EMPTY_IMAGE", "Please upload an image (PNG or JPEG).");
        }
        if (image.getSize() > MAX_IMAGE_BYTES) {
            throw StudyBloomException.badRequest("IMAGE_TOO_LARGE", "Handwritten note image exceeds 10MB limit.");
        }

        byte[] bytes;
        try {
            bytes = image.getBytes();
        } catch (IOException ex) {
            throw StudyBloomException.badRequest("IMAGE_READ_ERROR", "Unable to read uploaded image.");
        }

        if (!isPngOrJpeg(bytes)) {
            throw StudyBloomException.badRequest("INVALID_IMAGE_SIGNATURE", "Only PNG or JPEG images are supported.");
        }

        String baseUrl = properties.ocr() != null && properties.ocr().serviceUrl() != null
                && !properties.ocr().serviceUrl().isBlank()
                ? properties.ocr().serviceUrl().replaceAll("/+$", "")
                : "http://localhost:8000";

        try {
            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            String filename = image.getOriginalFilename() != null ? image.getOriginalFilename() : "note.png";
            body.add("file", new ByteArrayResource(bytes) {
                @Override
                public String getFilename() {
                    return filename;
                }
            });

            String raw = restClient.post()
                    .uri(baseUrl + "/ocr/extract")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(raw);
            String extracted = root.path("text").asText("").trim();
            if (extracted.isBlank()) {
                throw StudyBloomException.badRequest("OCR_NO_TEXT", "No readable text was detected in the uploaded image.");
            }
            return extracted;
        } catch (StudyBloomException ex) {
            throw ex;
        } catch (Exception ex) {
            throw StudyBloomException.badRequest("OCR_UNAVAILABLE",
                    "Could not reach the PaddleOCR microservice at " + baseUrl + ". Start the OCR service and retry.");
        }
    }

    private boolean isPngOrJpeg(byte[] b) {
        if (b.length < 4) return false;
        boolean png = (b[0] & 0xFF) == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47;
        boolean jpg = (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
        return png || jpg;
    }
}
