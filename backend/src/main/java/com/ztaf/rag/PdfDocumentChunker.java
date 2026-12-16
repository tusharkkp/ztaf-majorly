package com.ztaf.rag;

import com.ztaf.rag.RagModels.KnowledgeChunkDraft;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Extracts text page-by-page from PDF documents using Apache PDFBox
 * and slices each page into bounded, hashed RAG chunks.
 */
@Component
public class PdfDocumentChunker {

    private final MarkdownChunker markdownChunker;

    public PdfDocumentChunker(MarkdownChunker markdownChunker) {
        this.markdownChunker = markdownChunker;
    }

    public List<KnowledgeChunkDraft> chunk(String sourceName, String standardName, byte[] pdfBytes) {
        if (pdfBytes == null || pdfBytes.length == 0) {
            return List.of();
        }

        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            int totalPages = document.getNumberOfPages();
            PDFTextStripper stripper = new PDFTextStripper();
            List<KnowledgeChunkDraft> drafts = new ArrayList<>();

            for (int page = 1; page <= totalPages; page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String rawText = stripper.getText(document);
                String normalized = rawText == null ? "" : rawText.replace("\r\n", "\n").trim();
                if (!normalized.isBlank()) {
                    drafts.addAll(markdownChunker.chunkSection(
                            sourceName,
                            standardName,
                            "Page " + page,
                            normalized
                    ));
                }
            }
            return drafts;
        } catch (IOException ex) {
            throw new IllegalArgumentException("Unable to read PDF document '" + sourceName + "': " + ex.getMessage(), ex);
        }
    }
}
