package com.ztaf.rag;

import com.ztaf.rag.RagModels.KnowledgeChunkDraft;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PdfDocumentChunkerTest {

    private final PdfDocumentChunker pdfChunker = new PdfDocumentChunker(new MarkdownChunker());

    @Test
    void extractsTextPerPageAndGeneratesHashedChunks() throws Exception {
        byte[] pdfBytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            addPage(doc, "NIST SP 800-207 requires per-session least-privilege access.");
            addPage(doc, "AWS IAM recommends temporary STS credentials instead of static keys.");
            doc.save(out);
            pdfBytes = out.toByteArray();
        }

        List<KnowledgeChunkDraft> chunks = pdfChunker.chunk("nist-800-207.pdf", "NIST SP 800-207", pdfBytes);

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).sectionTitle()).isEqualTo("Page 1");
        assertThat(chunks.get(0).content()).contains("per-session least-privilege access");
        assertThat(chunks.get(1).sectionTitle()).isEqualTo("Page 2");
        assertThat(chunks.get(1).content()).contains("temporary STS credentials");
        assertThat(chunks.get(0).contentHash()).hasSize(64);
    }

    private void addPage(PDDocument doc, String text) throws Exception {
        PDPage page = new PDPage();
        doc.addPage(page);
        try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
            cs.beginText();
            cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
            cs.newLineAtOffset(50, 700);
            cs.showText(text);
            cs.endText();
        }
    }
}
