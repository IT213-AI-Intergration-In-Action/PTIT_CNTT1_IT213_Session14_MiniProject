package com.smarthub.module3_mcp.controller;

import com.smarthub.module2_agent.dto.ChatRequest;
import com.smarthub.module2_agent.dto.ChatResponse;
import com.smarthub.module3_mcp.server.McpToolsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Module 3 — MCP Analytics Controller
 *
 * API phân tích dữ liệu logistics thông qua Model Context Protocol.
 * ChatClient sử dụng McpToolsService tools để truy vấn CSDL và tạo báo cáo.
 *
 * Kiến trúc:
 *   HTTP Client → POST /api/v1/analytics/chat
 *     → ChatClient (với MCP tools)
 *       → MCP Server (McpToolsService @Tool methods)
 *         → PostgreSQL (read-only, LIMIT 100)
 *           → Markdown Report → LLM → Response
 *
 * So sánh với REST API thông thường:
 *   REST: Phải tạo từng endpoint cho từng loại báo cáo
 *   MCP:  AI tự khám phá tools phù hợp dựa trên câu hỏi tự nhiên
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/analytics")
@RequiredArgsConstructor
@Tag(name = "Module 3 — MCP", description = "Phân tích dữ liệu logistics qua Model Context Protocol")
public class McpAnalyticsController {

    private final ChatClient chatClient;
    private final McpToolsService mcpToolsService;

    private static final String ANALYTICS_SYSTEM_PROMPT = """
        Bạn là trợ lý phân tích dữ liệu logistics của RikkeiExpress.
        Nhiệm vụ: Phân tích hiệu suất vận hành và tạo báo cáo cho Ban Giám đốc.
        
        Bạn có quyền truy cập các công cụ phân tích dữ liệu:
        - queryDeliveriesByHub: Tra cứu đơn hàng theo bưu cục
        - generateHubPerformanceReport: Báo cáo hiệu suất tổng hợp
        - getWeeklyIncidentSummary: Thống kê sự cố tuần qua
        
        Quy tắc:
        1. Sử dụng đúng tool dựa trên yêu cầu của người dùng.
        2. Trình bày kết quả rõ ràng, có cấu trúc bằng Markdown.
        3. Đưa ra nhận xét và khuyến nghị dựa trên dữ liệu.
        4. Các bưu cục: HN-01 (Hà Nội), SG-02 (Sài Gòn), DN-03 (Đà Nẵng).
        5. TUYỆT ĐỐI không sửa, xóa hay thêm dữ liệu — chỉ đọc.
        """;

    /**
     * Phân tích dữ liệu logistics bằng ngôn ngữ tự nhiên qua MCP.
     *
     * Ví dụ câu hỏi:
     * - "Báo cáo hiệu suất bưu cục HN-01"
     * - "Tổng hợp số đơn giao trễ của tất cả bưu cục"
     * - "Có bao nhiêu sự cố CRITICAL đang mở?"
     */
    @PostMapping("/chat")
    @Operation(
        summary = "Phân tích dữ liệu logistics qua MCP",
        description = """
            Đặt câu hỏi phân tích dữ liệu bằng ngôn ngữ tự nhiên.
            ChatClient tự động chọn MCP Tool phù hợp để trả lời.
            
            **So sánh MCP vs REST API thông thường:**
            - REST: Cần tạo endpoint riêng cho mỗi loại báo cáo
            - MCP: AI tự khám phá tool qua Capabilities Exchange, linh hoạt hơn
            
            **Bảo mật SQL:**
            Tất cả truy vấn đi qua SafeSqlValidator:
            - Chỉ SELECT được phép
            - Tự động LIMIT 100
            - Từ chối DROP, DELETE, UPDATE, ALTER
            """,
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
            required = true,
            content = @Content(
                examples = {
                    @ExampleObject(
                        name = "Báo cáo bưu cục",
                        value = """
                            {
                              "message": "Tổng hợp hiệu suất vận hành bưu cục HN-01"
                            }
                            """
                    ),
                    @ExampleObject(
                        name = "Thống kê sự cố",
                        value = """
                            {
                              "message": "Bao nhiêu đơn giao trễ của bưu cục SG-02 trong tuần qua?"
                            }
                            """
                    ),
                    @ExampleObject(
                        name = "Đơn hàng DAMAGED",
                        value = """
                            {
                              "message": "Liệt kê tất cả đơn hàng bị hỏng hóc (DAMAGED) trong hệ thống"
                            }
                            """
                    )
                }
            )
        )
    )
    public ResponseEntity<ChatResponse> analyzeData(@RequestBody ChatRequest request) {
        if (request.getMessage() == null || request.getMessage().isBlank()) {
            return ResponseEntity.badRequest().body(
                ChatResponse.builder()
                    .reply("Vui lòng nhập câu hỏi phân tích dữ liệu.")
                    .build()
            );
        }

        log.info("[MCP-API] Nhận câu hỏi phân tích: '{}'", request.getMessage());

        try {
            // ChatClient gọi MCP tools từ McpToolsService
            // Trong Spring AI 2.x, tools từ cùng @Component có thể được pass trực tiếp
            String result = chatClient.prompt()
                .system(ANALYTICS_SYSTEM_PROMPT)
                .user(request.getMessage())
                .tools(mcpToolsService)
                .call()
                .content();

            log.info("[MCP-API] ✅ Phân tích xong, kết quả: {} chars", result.length());

            return ResponseEntity.ok(ChatResponse.builder()
                .reply(result)
                .actionTaken("MCP_ANALYSIS")
                .build());

        } catch (Exception e) {
            log.error("[MCP-API] ❌ Lỗi phân tích: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(
                ChatResponse.builder()
                    .reply("Hệ thống phân tích gặp sự cố. Vui lòng thử lại.")
                    .errorMessage(e.getMessage())
                    .build()
            );
        }
    }
}
