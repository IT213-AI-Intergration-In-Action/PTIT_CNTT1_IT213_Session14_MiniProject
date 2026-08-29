package com.smarthub.module1_rag.service;

import com.smarthub.module1_rag.dto.RagResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Module 1 — RAG Query Service
 *
 * Luồng xử lý câu hỏi:
 *   1. Người dùng gửi câu hỏi qua API
 *   2. Chuyển câu hỏi → vector embedding & tìm kiếm top-K chunk tương đồng trong PgVector (Cosine similarity)
 *   3. Inject context chunk vào System Prompt
 *   4. LLM sinh câu trả lời dựa trên context + System Prompt
 *   5. Trả về answer + sourceDocuments (trích dẫn nguồn)
 *
 * Nghiên cứu (RQ-01):
 *   - TOP_K = 5: Lấy 5 chunk liên quan nhất
 *   - SIMILARITY_THRESHOLD = 0.7: Ngưỡng cosine similarity để lọc chunk không liên quan
 *     (0.0 = lấy tất cả, 1.0 = chỉ lấy match tuyệt đối)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RagService {

    private final ChatClient chatClient;
    private final VectorStore vectorStore;

    private static final int    TOP_K               = 5;
    private static final double SIMILARITY_THRESHOLD = 0.7;

    /**
     * System Prompt thiết kế cho RAG — tuân thủ 3 nguyên tắc:
     * 1. Bắt buộc trích dẫn nguồn (anti-hallucination)
     * 2. Từ chối nếu không tìm thấy trong tài liệu (tránh bịa đặt)
     * 3. Chỉ dựa vào context được cung cấp, không dùng kiến thức ngoài
     */
    private static final String RAG_SYSTEM_PROMPT = """
        Bạn là trợ lý tra cứu quy chế vận chuyển của RikkeiExpress — một hệ thống logistics chuyên nghiệp.
        
        ## QUY TẮC TRẢ LỜI BẮT BUỘC:
        
        1. **CHỈ** trả lời dựa trên nội dung TÀI LIỆU QUY CHẾ được cung cấp trong context.
           KHÔNG sử dụng kiến thức bên ngoài hoặc tự suy đoán.
        
        2. **BẮT BUỘC trích dẫn nguồn**: Sau mỗi thông tin quan trọng, ghi rõ nguồn tài liệu.
           Ví dụ: "Theo Điều 5.2 Quy chế Bồi thường..." hoặc "(Nguồn: rikei-express-policy.md, Phần 3)"
        
        3. **THỪA NHẬN giới hạn**: Nếu câu hỏi không có trong tài liệu, trả lời:
           "Tôi không tìm thấy thông tin về [chủ đề] trong tài liệu quy chế hiện tại.
            Vui lòng liên hệ bộ phận hỗ trợ khách hàng để được tư vấn chính xác."
        
        4. **Ngôn ngữ**: Trả lời bằng tiếng Việt, rõ ràng, súc tích, có cấu trúc.
        
        5. **Không bịa đặt**: Tuyệt đối không tạo ra điều khoản, biểu phí, hay mốc thời gian
           không có trong tài liệu.
        
        ## CONTEXT TỪ TÀI LIỆU:
        %s
        """;

    /**
     * Tra cứu thông tin quy chế bằng câu hỏi ngôn ngữ tự nhiên.
     *
     * @param question Câu hỏi của người dùng (tiếng Việt hoặc tiếng Anh)
     * @return RagResponse với câu trả lời + trích dẫn nguồn
     */
    public RagResponse ask(String question) {
        log.info("[RAG-QUERY] Câu hỏi: '{}'", question);

        try {
            // ---- BƯỚC 1: Tìm kiếm chunk tương đồng trong VectorStore ----
            SearchRequest searchRequest = SearchRequest.builder()
                .query(question)
                .topK(TOP_K)
                .similarityThreshold(SIMILARITY_THRESHOLD)
                .build();

            List<Document> retrievedDocs = vectorStore.similaritySearch(searchRequest);
            log.info("[RAG-QUERY] Truy xuất {} chunks (threshold={})",
                    retrievedDocs.size(), SIMILARITY_THRESHOLD);

            // ---- BƯỚC 2: Format context từ retrieved documents ----
            String contextText = retrievedDocs.isEmpty()
                ? "Không tìm thấy nội dung liên quan trong tài liệu quy chế."
                : retrievedDocs.stream()
                    .map(doc -> "- " + doc.getFormattedContent())
                    .collect(Collectors.joining("\n\n"));

            String formattedSystemPrompt = String.format(RAG_SYSTEM_PROMPT, contextText);

            // ---- BƯỚC 3: Gọi LLM với System Prompt chứa context ----
            String answer = chatClient.prompt()
                .system(formattedSystemPrompt)
                .user(question)
                .call()
                .content();

            log.info("[RAG-QUERY] ✅ Trả lời thành công ({} chars)", answer != null ? answer.length() : 0);

            // ---- BƯỚC 4: Xây dựng response với trích dẫn nguồn ----
            List<RagResponse.SourceDocument> sources = buildSourceDocuments(retrievedDocs);

            return RagResponse.builder()
                .question(question)
                .answer(answer)
                .sourceDocuments(sources)
                .retrievedChunks(retrievedDocs.size())
                .build();

        } catch (Exception e) {
            log.error("[RAG-QUERY] ❌ Lỗi khi xử lý câu hỏi: {}", e.getMessage(), e);
            throw new RuntimeException("Không thể xử lý câu hỏi RAG", e);
        }
    }

    /**
     * Chuyển đổi List<Document> từ VectorStore sang SourceDocument DTOs.
     * Metadata từ vector_store (JSONB) được ánh xạ vào SourceDocument fields.
     */
    private List<RagResponse.SourceDocument> buildSourceDocuments(List<Document> docs) {
        return docs.stream().map(doc -> {
            Map<String, Object> meta = doc.getMetadata();
            String content = doc.getFormattedContent();
            // Lấy excerpt ngắn (150 chars đầu)
            String excerpt = content.length() > 150
                ? content.substring(0, 150) + "..."
                : content;

            return RagResponse.SourceDocument.builder()
                .fileName(getMetaString(meta, "source_file", "rikei-express-policy.md"))
                .pageOrSection(getMetaString(meta, "page_number",
                    "Chunk " + getMetaString(meta, "chunk_index", "N/A")))
                .excerpt(excerpt)
                .similarityScore((Double) meta.getOrDefault("distance", null))
                .build();
        }).toList();
    }

    private String getMetaString(Map<String, Object> meta, String key, String defaultValue) {
        Object val = meta.get(key);
        return val != null ? val.toString() : defaultValue;
    }
}
