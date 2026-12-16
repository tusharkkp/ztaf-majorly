package com.ztaf.rag;

import com.ztaf.rag.RagModels.KnowledgeChunkDraft;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Splits Markdown security standards and policies by section headings into bounded chunks.
 */
@Component
public class MarkdownChunker {

    private static final int DEFAULT_MAX_CHARS = 1200;
    private static final int DEFAULT_OVERLAP_CHARS = 150;

    public List<KnowledgeChunkDraft> chunk(String sourceName, String standardName, String markdown) {
        return chunk(sourceName, standardName, markdown, DEFAULT_MAX_CHARS, DEFAULT_OVERLAP_CHARS);
    }

    List<KnowledgeChunkDraft> chunk(
            String sourceName,
            String standardName,
            String markdown,
            int maxChars,
            int overlapChars) {
        if (markdown == null || markdown.isBlank()) {
            return List.of();
        }

        List<Section> sections = splitByHeadings(markdown);
        List<KnowledgeChunkDraft> drafts = new ArrayList<>();
        for (Section section : sections) {
            drafts.addAll(chunkSection(sourceName, standardName, section.title(), section.content(), maxChars, overlapChars));
        }
        return drafts;
    }

    /**
     * Splits a single logical section (e.g., Markdown heading or PDF page) into bounded, hashed chunks.
     */
    public List<KnowledgeChunkDraft> chunkSection(
            String sourceName,
            String standardName,
            String sectionTitle,
            String rawContent) {
        return chunkSection(sourceName, standardName, sectionTitle, rawContent, DEFAULT_MAX_CHARS, DEFAULT_OVERLAP_CHARS);
    }

    List<KnowledgeChunkDraft> chunkSection(
            String sourceName,
            String standardName,
            String sectionTitle,
            String rawContent,
            int maxChars,
            int overlapChars) {
        String body = rawContent == null ? "" : rawContent.trim();
        if (body.isEmpty()) {
            return List.of();
        }
        if (body.length() <= maxChars) {
            return List.of(buildDraft(sourceName, standardName, sectionTitle, body));
        }

        List<KnowledgeChunkDraft> drafts = new ArrayList<>();
        int start = 0;
        int part = 1;
        while (start < body.length()) {
            int end = Math.min(body.length(), start + maxChars);
            String slice = body.substring(start, end).trim();
            if (!slice.isEmpty()) {
                String title = sectionTitle + " (Part " + part++ + ")";
                drafts.add(buildDraft(sourceName, standardName, title, slice));
            }
            if (end >= body.length()) {
                break;
            }
            start = Math.max(start + 1, end - overlapChars);
        }
        return drafts;
    }

    private List<Section> splitByHeadings(String markdown) {
        String[] lines = markdown.replace("\r\n", "\n").split("\n");
        List<Section> sections = new ArrayList<>();

        String currentTitle = "Overview";
        StringBuilder currentBody = new StringBuilder();

        for (String line : lines) {
            if (line.startsWith("## ") || line.startsWith("### ")) {
                if (!currentBody.toString().isBlank()) {
                    sections.add(new Section(currentTitle, currentBody.toString()));
                }
                currentTitle = line.replaceFirst("^#{2,3}\\s+", "").trim();
                currentBody.setLength(0);
            } else if (line.startsWith("# ") && currentBody.toString().isBlank() && "Overview".equals(currentTitle)) {
                currentTitle = line.replaceFirst("^#\\s+", "").trim();
            } else {
                currentBody.append(line).append('\n');
            }
        }

        if (!currentBody.toString().isBlank()) {
            sections.add(new Section(currentTitle, currentBody.toString()));
        }
        return sections;
    }

    private KnowledgeChunkDraft buildDraft(
            String sourceName,
            String standardName,
            String sectionTitle,
            String content) {
        String hash = sha256(standardName + "|" + sectionTitle + "|" + content);
        return new KnowledgeChunkDraft(sourceName, standardName, sectionTitle, content, hash);
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private record Section(String title, String content) {
    }
}
