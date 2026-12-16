package com.ztaf.rag;

import com.ztaf.ai.GeminiLlmClient;
import com.ztaf.rag.RagModels.IngestionReport;
import com.ztaf.rag.RagModels.PolicyCitation;
import com.ztaf.rag.RagSearchService.SearchResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(KnowledgeBaseController.class)
class KnowledgeBaseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private KnowledgeIngestionService ingestionService;

    @MockitoBean
    private RagSearchService searchService;

    @MockitoBean
    private GeminiLlmClient geminiClient;

    @Test
    void ingestAndQueryKnowledgeBase() throws Exception {
        when(ingestionService.ingestFromDirectory()).thenReturn(
                new IngestionReport(3, 12, 12, true, "Indexed 12 chunks")
        );
        when(searchService.retrieve(eq("AdministratorAccess"), eq(4))).thenReturn(
                new SearchResult(
                        "PGVECTOR_COSINE",
                        List.of(new PolicyCitation(
                                1L,
                                "org-policies/org-iam-zero-trust-policy.md",
                                "Organizational Policy",
                                "ORG-IAM-01: Zero Standing Administrative Privileges",
                                "No IAM user may hold AdministratorAccess permanently.",
                                0.94
                        ))
                )
        );
        when(geminiClient.isConfigured()).thenReturn(true);
        when(geminiClient.generateText(anyString(), anyString()))
                .thenReturn("Violates [Organizational Policy | ORG-IAM-01].");

        mockMvc.perform(post("/api/v1/knowledge/ingest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chunksEmbedded").value(12));

        mockMvc.perform(post("/api/v1/knowledge/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"AdministratorAccess\",\"topK\":4,\"synthesizeAnswer\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retrievalMode").value("PGVECTOR_COSINE"))
                .andExpect(jsonPath("$.citations[0].standardName").value("Organizational Policy"))
                .andExpect(jsonPath("$.synthesizedAnswer").value("Violates [Organizational Policy | ORG-IAM-01]."));
    }

    @Test
    void uploadsPdfPolicyAndRejectsNonPdfFiles() throws Exception {
        when(ingestionService.ingestPdf(eq("nist.pdf"), eq("NIST SP 800-207"), any()))
                .thenReturn(new IngestionReport(1, 5, 5, true, "Indexed 5 chunks"));

        MockMultipartFile pdfFile = new MockMultipartFile(
                "file",
                "nist.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                "%PDF-1.4 dummy".getBytes()
        );

        mockMvc.perform(multipart("/api/v1/knowledge/upload-pdf")
                        .file(pdfFile)
                        .param("standardName", "NIST SP 800-207"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chunksProcessed").value(5));

        MockMultipartFile txtFile = new MockMultipartFile(
                "file",
                "notes.txt",
                MediaType.TEXT_PLAIN_VALUE,
                "not a pdf".getBytes()
        );

        mockMvc.perform(multipart("/api/v1/knowledge/upload-pdf").file(txtFile))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Only .pdf files are supported on /upload-pdf"));
    }
}
