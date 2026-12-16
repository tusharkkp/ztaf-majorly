package com.ztaf.rag;

import com.ztaf.rag.RagModels.KnowledgeChunkSummary;
import com.ztaf.rag.RagModels.PolicyCitation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Retrieves top-K policy citations using pgvector cosine similarity with keyword fallback.
 */
@Service
public class RagSearchService {

    public record SearchResult(String retrievalMode, List<PolicyCitation> citations) {
    }

    private final OpenRouterEmbeddingClient embeddingClient;
    private final KnowledgeVectorRepository vectorRepository;

    public RagSearchService(
            OpenRouterEmbeddingClient embeddingClient,
            KnowledgeVectorRepository vectorRepository) {
        this.embeddingClient = embeddingClient;
        this.vectorRepository = vectorRepository;
    }

    @Transactional(readOnly = true)
    public SearchResult retrieve(String query, int topK) {
        int limit = Math.max(1, Math.min(topK, 10));
        if (embeddingClient.isConfigured()) {
            float[] queryVector = embeddingClient.embedSingle(query);
            List<PolicyCitation> vectorHits = vectorRepository.searchByEmbedding(queryVector, limit);
            if (!vectorHits.isEmpty()) {
                return new SearchResult("PGVECTOR_COSINE", vectorHits);
            }
        }
        return new SearchResult("KEYWORD_FALLBACK", vectorRepository.keywordFallbackSearch(query, limit));
    }

    @Transactional(readOnly = true)
    public List<KnowledgeChunkSummary> listChunks() {
        return vectorRepository.listChunks();
    }
}
