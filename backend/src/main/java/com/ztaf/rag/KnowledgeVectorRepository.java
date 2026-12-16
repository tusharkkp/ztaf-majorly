package com.ztaf.rag;

import com.ztaf.rag.RagModels.KnowledgeChunkDraft;
import com.ztaf.rag.RagModels.KnowledgeChunkSummary;
import com.ztaf.rag.RagModels.PolicyCitation;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Performs pgvector cosine similarity queries and idempotent chunk upserts via JdbcTemplate.
 */
@Repository
public class KnowledgeVectorRepository {

    private final JdbcTemplate jdbcTemplate;

    public KnowledgeVectorRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void upsertChunk(KnowledgeChunkDraft draft, float[] embedding) {
        String vectorLiteral = embedding != null ? toVectorLiteral(embedding) : null;
        String sql = """
                INSERT INTO knowledge_chunks (source_name, standard_name, section_title, content, embedding, content_hash)
                VALUES (?, ?, ?, ?, CAST(? AS vector), ?)
                ON CONFLICT (content_hash) DO UPDATE
                SET embedding = COALESCE(EXCLUDED.embedding, knowledge_chunks.embedding)
                """;
        jdbcTemplate.update(
                sql,
                draft.sourceName(),
                draft.standardName(),
                draft.sectionTitle(),
                draft.content(),
                vectorLiteral,
                draft.contentHash()
        );
    }

    public List<KnowledgeChunkSummary> listChunks() {
        String sql = """
                SELECT id, source_name, standard_name, section_title, content, (embedding IS NOT NULL) AS has_embedding, created_at
                FROM knowledge_chunks
                ORDER BY standard_name ASC, id ASC
                """;
        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            Timestamp ts = rs.getTimestamp("created_at");
            return new KnowledgeChunkSummary(
                    rs.getLong("id"),
                    rs.getString("source_name"),
                    rs.getString("standard_name"),
                    rs.getString("section_title"),
                    rs.getString("content"),
                    rs.getBoolean("has_embedding"),
                    ts != null ? ts.toInstant() : Instant.now()
            );
        });
    }

    public List<PolicyCitation> searchByEmbedding(float[] queryVector, int topK) {
        String literal = toVectorLiteral(queryVector);
        String sql = """
                SELECT id, source_name, standard_name, section_title, content,
                       1 - (embedding <=> CAST(? AS vector)) AS similarity
                FROM knowledge_chunks
                WHERE embedding IS NOT NULL
                ORDER BY embedding <=> CAST(? AS vector) ASC
                LIMIT ?
                """;
        return jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new PolicyCitation(
                        rs.getLong("id"),
                        rs.getString("source_name"),
                        rs.getString("standard_name"),
                        rs.getString("section_title"),
                        rs.getString("content"),
                        rs.getDouble("similarity")
                ),
                literal,
                literal,
                topK
        );
    }

    public List<PolicyCitation> keywordFallbackSearch(String query, int topK) {
        List<String> terms = Arrays.stream(query.toLowerCase(Locale.ROOT).split("[^a-z0-9_-]+"))
                .filter(t -> t.length() >= 3)
                .distinct()
                .toList();

        List<KnowledgeChunkSummary> allChunks = listChunks();
        return allChunks.stream()
                .map(chunk -> {
                    String haystack = (chunk.standardName() + " " + chunk.sectionTitle() + " " + chunk.content())
                            .toLowerCase(Locale.ROOT);
                    long hits = terms.stream().filter(haystack::contains).count();
                    double score = terms.isEmpty() ? 0.0 : (double) hits / terms.size();
                    return new PolicyCitation(
                            chunk.id(),
                            chunk.sourceName(),
                            chunk.standardName(),
                            chunk.sectionTitle(),
                            chunk.content(),
                            score
                    );
                })
                .filter(c -> c.similarityScore() > 0.0)
                .sorted(Comparator.comparingDouble(PolicyCitation::similarityScore).reversed())
                .limit(topK)
                .toList();
    }

    String toVectorLiteral(float[] vector) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(vector[i]);
        }
        sb.append(']');
        return sb.toString();
    }
}
