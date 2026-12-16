package com.ztaf.rag;

import com.ztaf.rag.RagModels.IngestionReport;
import com.ztaf.rag.RagModels.KnowledgeChunkDraft;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Loads Markdown and PDF security standards from disk or API uploads, chunks them,
 * generates OpenRouter embeddings when configured, and stores them in pgvector.
 */
@Service
public class KnowledgeIngestionService {

    private static final int EMBEDDING_BATCH_SIZE = 32;

    private final MarkdownChunker chunker;
    private final PdfDocumentChunker pdfChunker;
    private final OpenRouterEmbeddingClient embeddingClient;
    private final KnowledgeVectorRepository vectorRepository;
    private final Path knowledgeBaseDir;

    public KnowledgeIngestionService(
            MarkdownChunker chunker,
            PdfDocumentChunker pdfChunker,
            OpenRouterEmbeddingClient embeddingClient,
            KnowledgeVectorRepository vectorRepository,
            @Value("${ztaf.rag.knowledge-base-dir:../knowledge-base}") String knowledgeBaseDir) {
        this.chunker = chunker;
        this.pdfChunker = pdfChunker;
        this.embeddingClient = embeddingClient;
        this.vectorRepository = vectorRepository;
        this.knowledgeBaseDir = Path.of(knowledgeBaseDir).normalize();
    }

    @Transactional
    public IngestionReport ingestFromDirectory() {
        if (!Files.exists(knowledgeBaseDir)) {
            throw new IllegalStateException("Knowledge base directory not found: " + knowledgeBaseDir.toAbsolutePath());
        }

        List<Path> supportedFiles;
        try (Stream<Path> walk = Files.walk(knowledgeBaseDir)) {
            supportedFiles = walk
                    .filter(Files::isRegularFile)
                    .filter(this::isSupportedKnowledgeFile)
                    .sorted()
                    .toList();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to scan knowledge base directory", ex);
        }

        List<KnowledgeChunkDraft> allDrafts = new ArrayList<>();
        for (Path file : supportedFiles) {
            try {
                String relativeSource = knowledgeBaseDir.relativize(file).toString().replace('\\', '/');
                String standardName = resolveStandardName(relativeSource);
                if (relativeSource.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                    allDrafts.addAll(pdfChunker.chunk(relativeSource, standardName, Files.readAllBytes(file)));
                } else {
                    allDrafts.addAll(chunker.chunk(relativeSource, standardName, Files.readString(file)));
                }
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to read knowledge file: " + file, ex);
            }
        }

        return persistDrafts(supportedFiles.size(), allDrafts);
    }

    @Transactional
    public IngestionReport ingestMarkdown(String sourceName, String standardName, String markdownContent) {
        List<KnowledgeChunkDraft> drafts = chunker.chunk(sourceName, standardName, markdownContent);
        return persistDrafts(1, drafts);
    }

    @Transactional
    public IngestionReport ingestPdf(String sourceName, String standardName, byte[] pdfBytes) {
        List<KnowledgeChunkDraft> drafts = pdfChunker.chunk(sourceName, standardName, pdfBytes);
        return persistDrafts(1, drafts);
    }

    private IngestionReport persistDrafts(int filesProcessed, List<KnowledgeChunkDraft> drafts) {
        if (drafts.isEmpty()) {
            return new IngestionReport(filesProcessed, 0, 0, false, "No chunks extracted from source documents.");
        }

        boolean apiConfigured = embeddingClient.isConfigured();
        int embeddedCount = 0;

        if (apiConfigured) {
            for (int start = 0; start < drafts.size(); start += EMBEDDING_BATCH_SIZE) {
                int end = Math.min(drafts.size(), start + EMBEDDING_BATCH_SIZE);
                List<KnowledgeChunkDraft> batch = drafts.subList(start, end);
                List<String> texts = batch.stream()
                        .map(d -> d.standardName() + " - " + d.sectionTitle() + "\n" + d.content())
                        .toList();
                List<float[]> vectors = embeddingClient.embedBatch(texts);
                for (int i = 0; i < batch.size(); i++) {
                    vectorRepository.upsertChunk(batch.get(i), vectors.get(i));
                    embeddedCount++;
                }
            }
            return new IngestionReport(
                    filesProcessed,
                    drafts.size(),
                    embeddedCount,
                    true,
                    "Indexed " + drafts.size() + " chunks with OpenRouter embeddings into pgvector."
            );
        } else {
            for (KnowledgeChunkDraft draft : drafts) {
                vectorRepository.upsertChunk(draft, null);
            }
            return new IngestionReport(
                    filesProcessed,
                    drafts.size(),
                    0,
                    false,
                    "Stored " + drafts.size() + " chunks without vectors (OPENROUTER_API_KEY not set; keyword fallback active)."
            );
        }
    }

    private boolean isSupportedKnowledgeFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if ("readme.md".equals(name)) {
            return false;
        }
        return name.endsWith(".md") || name.endsWith(".pdf");
    }

    private String resolveStandardName(String relativePath) {
        if (relativePath.startsWith("nist-sp-800-207")) return "NIST SP 800-207";
        if (relativePath.startsWith("aws-iam-best-practices")) return "AWS IAM Best Practices";
        if (relativePath.startsWith("org-policies")) return "Organizational Policy";
        return "Custom Zero Trust Policy";
    }
}
