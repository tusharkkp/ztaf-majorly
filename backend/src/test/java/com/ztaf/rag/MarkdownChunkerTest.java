package com.ztaf.rag;

import com.ztaf.rag.RagModels.KnowledgeChunkDraft;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MarkdownChunkerTest {

    private final MarkdownChunker chunker = new MarkdownChunker();

    @Test
    void splitsBySectionsAndGeneratesDeterministicHashes() {
        String md = """
                # NIST SP 800-207
                
                ## Tenet 3: Per-Session Access
                Access is granted per session using temporary credentials.
                
                ## Tenet 4: Dynamic Policy
                Static wildcard policies violate continuous evaluation.
                """;

        List<KnowledgeChunkDraft> chunks = chunker.chunk("zero-trust.md", "NIST SP 800-207", md);

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).sectionTitle()).isEqualTo("Tenet 3: Per-Session Access");
        assertThat(chunks.get(1).sectionTitle()).isEqualTo("Tenet 4: Dynamic Policy");
        assertThat(chunks.get(0).contentHash()).hasSize(64);
        assertThat(chunks.get(0).contentHash())
                .isEqualTo(chunker.chunk("zero-trust.md", "NIST SP 800-207", md).get(0).contentHash());
    }
}
