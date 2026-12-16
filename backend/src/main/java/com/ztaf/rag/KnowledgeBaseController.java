package com.ztaf.rag;

import com.ztaf.ai.GeminiLlmClient;
import com.ztaf.rag.RagModels.IngestionReport;
import com.ztaf.rag.RagModels.KnowledgeChunkSummary;
import com.ztaf.rag.RagModels.PolicyUploadRequest;
import com.ztaf.rag.RagModels.RagQueryRequest;
import com.ztaf.rag.RagModels.RagQueryResponse;
import com.ztaf.rag.RagSearchService.SearchResult;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Exposes RAG knowledge base management, Markdown/PDF ingestion, and grounded retrieval endpoints.
 */
@RestController
@RequestMapping("/api/v1/knowledge")
public class KnowledgeBaseController {

    private final KnowledgeIngestionService ingestionService;
    private final RagSearchService searchService;
    private final GeminiLlmClient geminiClient;

    public KnowledgeBaseController(
            KnowledgeIngestionService ingestionService,
            RagSearchService searchService,
            GeminiLlmClient geminiClient) {
        this.ingestionService = ingestionService;
        this.searchService = searchService;
        this.geminiClient = geminiClient;
    }

    @GetMapping("/chunks")
    public List<KnowledgeChunkSummary> listChunks() {
        return searchService.listChunks();
    }

    @PostMapping("/ingest")
    public ResponseEntity<?> ingestDirectory() {
        try {
            IngestionReport report = ingestionService.ingestFromDirectory();
            return ResponseEntity.ok(report);
        } catch (IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping("/upload")
    public ResponseEntity<?> uploadPolicy(@Valid @RequestBody PolicyUploadRequest request) {
        try {
            IngestionReport report = ingestionService.ingestMarkdown(
                    request.sourceName(),
                    request.standardName(),
                    request.markdownContent()
            );
            return ResponseEntity.ok(report);
        } catch (IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping(value = "/upload-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadPdf(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "standardName", defaultValue = "Custom Zero Trust Policy") String standardName) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Uploaded PDF file is empty"));
        }
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "uploaded-policy.pdf";
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            return ResponseEntity.badRequest().body(Map.of("error", "Only .pdf files are supported on /upload-pdf"));
        }
        try {
            IngestionReport report = ingestionService.ingestPdf(fileName, standardName.trim(), file.getBytes());
            return ResponseEntity.ok(report);
        } catch (IOException | IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping("/query")
    public ResponseEntity<?> queryKnowledgeBase(@Valid @RequestBody RagQueryRequest request) {
        int topK = request.topK() != null ? request.topK() : 4;
        SearchResult result = searchService.retrieve(request.query(), topK);

        String synthesized = null;
        if (Boolean.TRUE.equals(request.synthesizeAnswer())) {
            if (!geminiClient.isConfigured()) {
                synthesized = "GEMINI_API_KEY is not configured; returning retrieved policy citations only.";
            } else if (result.citations().isEmpty()) {
                synthesized = "No matching policy chunks found in the knowledge base. Run Sync Knowledge Base first.";
            } else {
                String context = result.citations().stream()
                        .map(c -> "[%s | %s] %s".formatted(c.standardName(), c.sectionTitle(), c.snippet()))
                        .collect(Collectors.joining("\n\n"));
                String systemPrompt = """
                        You are an AWS IAM Zero Trust security analyst. Answer concisely using ONLY the provided policy context.
                        Cite standard names and section titles in square brackets.
                        """;
                String userPrompt = "Question: " + request.query() + "\n\nPolicy Context:\n" + context;
                synthesized = geminiClient.generateText(systemPrompt, userPrompt);
            }
        }

        return ResponseEntity.ok(new RagQueryResponse(
                request.query(),
                result.retrievalMode(),
                result.citations(),
                synthesized
        ));
    }
}
