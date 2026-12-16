package com.ztaf.rag;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;
import java.util.List;

/**
 * Immutable DTOs for RAG knowledge ingestion, vector retrieval, and policy citations.
 */
public final class RagModels {

    private RagModels() {
    }

    public record KnowledgeChunkDraft(
            String sourceName,
            String standardName,
            String sectionTitle,
            String content,
            String contentHash
    ) {
    }

    public record KnowledgeChunkSummary(
            Long id,
            String sourceName,
            String standardName,
            String sectionTitle,
            String content,
            boolean hasEmbedding,
            Instant createdAt
    ) {
    }

    public record PolicyCitation(
            Long chunkId,
            String sourceName,
            String standardName,
            String sectionTitle,
            String snippet,
            double similarityScore
    ) {
    }

    public record IngestionReport(
            int filesProcessed,
            int chunksProcessed,
            int chunksEmbedded,
            boolean embeddingApiUsed,
            String message
    ) {
    }

    public record PolicyUploadRequest(
            @NotBlank String sourceName,
            @NotBlank String standardName,
            @NotBlank String markdownContent
    ) {
    }

    public record RagQueryRequest(
            @NotBlank String query,
            Integer topK,
            Boolean synthesizeAnswer
    ) {
    }

    public record RagQueryResponse(
            String query,
            String retrievalMode,
            List<PolicyCitation> citations,
            String synthesizedAnswer
    ) {
    }
}
