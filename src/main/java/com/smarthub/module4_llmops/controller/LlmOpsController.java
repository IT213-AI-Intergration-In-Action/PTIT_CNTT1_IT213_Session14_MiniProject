package com.smarthub.module4_llmops.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Module 4 — LLMOps Controller
 *
 * Cung cấp thông tin về cấu hình Observability và trạng thái hệ thống.
 * Dữ liệu thực tế (Traces, Token Usage, Latency) được xem trên Langfuse Dashboard.
 *
 * Nghiên cứu (RQ-04):
 *   - Trace Hierarchy: LLM call → Tool call → DB call (cây phân cấp)
 *   - Cost Optimization: RAG vs In-Context so sánh token usage
 *   - Infinite Loop Guard: max-iterations = 6 trong Agent
 *
 * Langfuse Integration:
 *   - Tất cả lượt gọi LLM được tự động trace qua OpenTelemetry (profile: cloud)
 *   - Xem tại: https://cloud.langfuse.com
 *   - Dữ liệu: Traces, Spans, Latency, prompt_tokens, completion_tokens, cost USD
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/llmops")
@RequiredArgsConstructor
@Tag(name = "Module 4 — LLMOps",
     description = "Giám sát Observability, Latency & Token Cost với Langfuse")
public class LlmOpsController {

    private final Environment environment;

    @Value("${spring.application.name:smarthub}")
    private String appName;

    /**
     * Lấy thông tin cấu hình Observability của hệ thống.
     */
    @GetMapping("/status")
    @Operation(
        summary = "Trạng thái LLMOps Observability",
        description = """
            Trả về thông tin cấu hình Observability hiện tại:
            - Active profile (local/cloud)
            - LLM model đang dùng
            - Trạng thái Langfuse integration
            - Cấu hình max-iterations (chống vòng lặp vô hạn)
            
            **Langfuse Dashboard** (profile cloud):
            Tất cả lượt gọi LLM được tự động trace qua OpenTelemetry.
            Xem traces tại: https://cloud.langfuse.com
            
            **Cấu trúc Trace phân cấp:**
            ```
            Trace: POST /api/v1/operations/chat
            ├── Span: ChatClient.call()
            │   ├── Span: LLM Request (gpt-4o-mini)
            │   ├── Span: Tool: createIncident
            │   │   └── Span: DB INSERT incidents
            │   └── Span: Tool: updateDeliveryStatus
            │       └── Span: DB UPDATE deliveries
            └── Span: Response (latency + tokens)
            ```
            """
    )
    public ResponseEntity<Map<String, Object>> getObservabilityStatus() {
        String[] activeProfiles = environment.getActiveProfiles();
        boolean isCloudProfile  = Arrays.asList(activeProfiles).contains("cloud");
        boolean isLocalProfile  = Arrays.asList(activeProfiles).contains("local");

        Map<String, Object> status = new LinkedHashMap<>();

        // ---- Thông tin cơ bản ----
        status.put("applicationName", appName);
        status.put("timestamp", LocalDateTime.now().format(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        status.put("activeProfiles", activeProfiles);

        // ---- LLM Config ----
        Map<String, String> llmConfig = new LinkedHashMap<>();
        if (isCloudProfile) {
            llmConfig.put("provider", "OpenAI");
            llmConfig.put("chatModel", environment.getProperty(
                "spring.ai.openai.chat.model", "gpt-4o-mini"));
            llmConfig.put("embeddingModel", environment.getProperty(
                "spring.ai.openai.embedding.model", "text-embedding-3-small"));
            llmConfig.put("embeddingDimensions", "768");
        } else if (isLocalProfile) {
            llmConfig.put("provider", "Ollama");
            llmConfig.put("chatModel", environment.getProperty(
                "spring.ai.ollama.chat.model", "llama3.2"));
            llmConfig.put("embeddingModel", environment.getProperty(
                "spring.ai.ollama.embedding.model", "nomic-embed-text"));
            llmConfig.put("embeddingDimensions", "768");
            llmConfig.put("ollamaBaseUrl", environment.getProperty(
                "spring.ai.ollama.base-url", "http://localhost:11434"));
        } else {
            llmConfig.put("provider", "Unknown (no profile active)");
        }
        status.put("llmConfiguration", llmConfig);

        // ---- Observability Config ----
        Map<String, Object> observabilityConfig = new LinkedHashMap<>();
        observabilityConfig.put("langfuseEnabled", isCloudProfile);
        observabilityConfig.put("tracingEnabled", true);
        observabilityConfig.put("samplingProbability", "1.0 (100%)");
        observabilityConfig.put("otlpProtocol", "HTTP/Protobuf");

        if (isCloudProfile) {
            observabilityConfig.put("langfuseEndpoint", "https://cloud.langfuse.com/api/public/otel");
            observabilityConfig.put("dashboardUrl", "https://cloud.langfuse.com");
            observabilityConfig.put("metricsTracked",
                new String[]{"prompt_tokens", "completion_tokens", "total_tokens",
                             "latency_ms", "cost_usd", "model_name"});
        } else {
            observabilityConfig.put("note",
                "Langfuse tracing chỉ hoạt động với profile 'cloud'. " +
                "Dùng --spring.profiles.active=cloud để enable.");
        }
        status.put("observabilityConfiguration", observabilityConfig);

        // ---- Agent Safety Config ----
        Map<String, Object> safetyConfig = new LinkedHashMap<>();
        safetyConfig.put("maxToolIterations", 6);
        safetyConfig.put("infiniteLoopGuard", true);
        safetyConfig.put("zeroCrashPolicy", true);
        safetyConfig.put("sqlSafeValidator", true);
        safetyConfig.put("sqlAllowedCommands", new String[]{"SELECT"});
        safetyConfig.put("sqlAutoLimit", 100);
        safetyConfig.put("stdioPollutionGuard", "logback-spring.xml → System.err");
        status.put("safetyConfiguration", safetyConfig);

        // ---- Endpoints Registry ----
        Map<String, String> endpoints = new LinkedHashMap<>();
        endpoints.put("Module 1 RAG — Ask",           "GET  /api/v1/rag/ask?question=...");
        endpoints.put("Module 1 RAG — Ingest Default","POST /api/v1/rag/ingest/default");
        endpoints.put("Module 1 RAG — Ingest File",   "POST /api/v1/rag/ingest");
        endpoints.put("Module 2 Agent — Chat",         "POST /api/v1/operations/chat");
        endpoints.put("Module 3 MCP — Analytics",      "POST /api/v1/analytics/chat");
        endpoints.put("Module 4 LLMOps — Status",      "GET  /api/v1/llmops/status");
        endpoints.put("Swagger UI",                    "GET  /swagger-ui.html");
        endpoints.put("OpenAPI Spec",                  "GET  /api-docs");
        endpoints.put("MCP Server Endpoint",           "GET  /mcp/sse (SSE transport)");
        status.put("apiEndpoints", endpoints);

        // ---- Research Notes ----
        Map<String, String> research = new LinkedHashMap<>();
        research.put("RQ-01 RAG Chunking", "TokenTextSplitter(size=500, overlap=50), threshold=0.7");
        research.put("RQ-02 Agent Tools",  "@Tool annotation, 3 tools: create/update/get");
        research.put("RQ-03 MCP Protocol", "HTTP/SSE transport, SafeSqlValidator, SELECT only");
        research.put("RQ-04 LLMOps",       "OpenTelemetry → Langfuse, max-iterations=6");
        status.put("researchNotes", research);

        log.info("[LLMOPS] Status endpoint called. Profile: {}", Arrays.toString(activeProfiles));
        return ResponseEntity.ok(status);
    }

    /**
     * Thông tin hướng dẫn xem Langfuse Dashboard.
     */
    @GetMapping("/langfuse-guide")
    @Operation(
        summary = "Hướng dẫn xem Langfuse Dashboard",
        description = "Trả về hướng dẫn cách xem Trace, Latency và Token Cost trên Langfuse."
    )
    public ResponseEntity<Map<String, Object>> getLangfuseGuide() {
        return ResponseEntity.ok(Map.of(
            "title", "Hướng dẫn xem Langfuse Dashboard (Module 4 — LLMOps)",
            "prerequisite", "Chạy app với profile 'cloud': ./gradlew bootRun --args='--spring.profiles.active=cloud'",
            "steps", new String[]{
                "1. Đăng ký tài khoản tại https://cloud.langfuse.com",
                "2. Tạo Project → lấy PUBLIC_KEY và SECRET_KEY",
                "3. Tính LANGFUSE_AUTH_HEADER: echo -n 'pk-xxx:sk-xxx' | base64",
                "4. Set env vars: OPENAI_API_KEY, LANGFUSE_AUTH_HEADER",
                "5. Chạy app với profile cloud",
                "6. Gọi bất kỳ AI endpoint (rag/ask, operations/chat, analytics/chat)",
                "7. Vào Langfuse Dashboard → Traces để xem cây phân cấp",
                "8. Click vào Trace → xem từng Span: LLM call, Tool call, Latency, Tokens"
            },
            "keyMetrics", Map.of(
                "prompt_tokens",     "Số token đầu vào (System + User Prompt)",
                "completion_tokens", "Số token phản hồi từ LLM",
                "total_tokens",      "Tổng token = prompt + completion",
                "latency_ms",        "Thời gian phản hồi toàn bộ request (ms)",
                "cost_usd",          "Chi phí ước tính bằng USD ($)",
                "model_name",        "Tên model LLM được sử dụng"
            ),
            "costOptimizationTip",
                "So sánh token usage giữa RAG (ít token, chỉ context liên quan) " +
                "vs In-Context (nhiều token, đưa toàn bộ tài liệu vào prompt). " +
                "RAG tiết kiệm 60-80% token cost trong thực tế."
        ));
    }
}
