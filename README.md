# SmartHub — AI-Powered Smart Logistics Operations Center

> Trung tâm vận hành logistics thông minh tích hợp AI  
> **Spring Boot 4.1.1** + **Spring AI 2.0.1** | **Java 21** | **Gradle**

---

## Tổng quan

SmartHub là backend hệ thống logistics tích hợp AI với **4 phân hệ nghiên cứu**:

| Module | Phân hệ | API Endpoint |
|--------|---------|-------------|
| 1 | **RAG** — Tra cứu quy chế | `GET /api/v1/rag/ask` |
| 2 | **Agent** — Điều phối sự cố | `POST /api/v1/operations/chat` |
| 3 | **MCP** — Phân tích dữ liệu | `POST /api/v1/analytics/chat` |
| 4 | **LLMOps** — Giám sát & Chi phí | `GET /api/v1/llmops/status` |

## Cấu trúc dự án

```
smarthub/
├── build.gradle                          # Gradle build với Spring AI BOM
├── settings.gradle
└── src/main/
    ├── java/com/smarthub/
    │   ├── SmartHubApplication.java
    │   ├── config/
    │   │   └── OpenApiConfig.java        # Swagger UI config
    │   ├── entity/                        # JPA entities
    │   │   ├── Delivery.java
    │   │   └── Incident.java
    │   ├── repository/                    # Spring Data JPA
    │   │   ├── DeliveryRepository.java
    │   │   └── IncidentRepository.java
    │   ├── module1_rag/                   # RAG — Tra cứu quy chế
    │   │   ├── controller/RagController.java
    │   │   ├── service/RagService.java
    │   │   ├── service/DocumentIngestionService.java
    │   │   └── dto/RagResponse.java
    │   ├── module2_agent/                 # Agent — Xử lý sự cố
    │   │   ├── controller/OperationsController.java
    │   │   ├── service/OperationsAgentService.java
    │   │   ├── tools/LogisticsToolService.java
    │   │   └── dto/
    │   ├── module3_mcp/                   # MCP — Analytics
    │   │   ├── controller/McpAnalyticsController.java
    │   │   ├── server/McpToolsService.java
    │   │   └── util/SafeSqlValidator.java
    │   └── module4_llmops/               # LLMOps — Observability
    │       └── controller/LlmOpsController.java
    └── resources/
        ├── application.yml               # Cấu hình chung
        ├── application-local.yml         # ← Ollama (local inference)
        ├── application-cloud.yml         # ← OpenAI + Langfuse
        ├── logback-spring.xml            # Stdio pollution guard
        ├── db/
        │   ├── schema.sql                # DDL: deliveries, incidents
        │   └── data.sql                  # 12 đơn hàng mẫu
        └── documents/
            └── rikei-express-policy.md   # Tài liệu quy chế (RAG source)
```

---

## Prerequisites

### Chung
- Java 21 LTS
- Docker (cho PostgreSQL với pgvector)
- Gradle 8.x (hoặc dùng `./gradlew`)

### Profile `local` (Ollama)
- [Ollama](https://ollama.ai) đang chạy tại `http://localhost:11434`
```bash
ollama pull llama3.2
ollama pull nomic-embed-text
```

### Profile `cloud` (OpenAI + Langfuse)
- OpenAI API Key
- (Tuỳ chọn) Langfuse account tại [cloud.langfuse.com](https://cloud.langfuse.com)

---

## Khởi động nhanh

### 1. Khởi động PostgreSQL với pgvector

```bash
docker run -d \
  --name smarthub-postgres \
  -e POSTGRES_DB=smarthub \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=postgres \
  -p 5432:5432 \
  pgvector/pgvector:pg16
```

### 2. Chạy với Profile `local` (Ollama)

```bash
# Đảm bảo Ollama đang chạy
ollama serve

# Chạy SmartHub
./gradlew bootRun --args='--spring.profiles.active=local'
```

### 3. Chạy với Profile `cloud` (OpenAI + Langfuse)

```bash
# Set environment variables
export OPENAI_API_KEY=sk-your-key-here

# Tuỳ chọn Langfuse (để trống nếu không dùng)
export LANGFUSE_AUTH_HEADER=$(echo -n "pk-lf-xxx:sk-lf-xxx" | base64)

# Chạy SmartHub
./gradlew bootRun --args='--spring.profiles.active=cloud'

# Trên Windows PowerShell:
$env:OPENAI_API_KEY="sk-your-key-here"
.\gradlew.bat bootRun --args='--spring.profiles.active=cloud'
```

---

## Sử dụng các API

### Swagger UI
Mở trình duyệt tại: **http://localhost:8080/swagger-ui.html**

### Module 1 — RAG: Tra cứu quy chế

```bash
# Nạp tài liệu quy chế vào VectorStore (chạy một lần)
curl -X POST http://localhost:8080/api/v1/rag/ingest/default

# Tra cứu quy chế
curl "http://localhost:8080/api/v1/rag/ask?question=Mức bồi thường khi hàng bị hỏng là bao nhiêu?"
```

### Module 2 — Agent: Báo cáo sự cố

```bash
curl -X POST http://localhost:8080/api/v1/operations/chat \
  -H "Content-Type: application/json" \
  -d '{"message": "Đơn RK-2026-001 của tôi bị ướt sũng hỏng đồ ở kho Hà Nội, đề nghị kiểm tra ngay"}'
```

### Module 3 — MCP: Phân tích dữ liệu

```bash
curl -X POST http://localhost:8080/api/v1/analytics/chat \
  -H "Content-Type: application/json" \
  -d '{"message": "Tổng hợp hiệu suất bưu cục HN-01 tuần này"}'
```

### Module 4 — LLMOps: Trạng thái hệ thống

```bash
curl http://localhost:8080/api/v1/llmops/status
curl http://localhost:8080/api/v1/llmops/langfuse-guide
```

---

## Nghiên cứu trọng tâm

### RQ-01: Chiến lược Chunking (Module 1 — RAG)
- **Chunk Size**: 500 tokens (thử nghiệm: 300, 500, 1000)
- **Overlap**: 50 tokens (~10%)
- **Similarity Threshold**: 0.7 (ngưỡng cosine similarity)
- **Top-K**: 5 chunks

### RQ-02: Function Calling (Module 2 — Agent)
- 3 @Tool methods: `createIncident`, `updateDeliveryStatus`, `getDeliveryStatus`
- JSON Schema tự động sinh bởi Spring AI
- **Zero Crash Policy**: mọi exception đều được bắt

### RQ-03: MCP Protocol (Module 3)
- **Transport**: HTTP/SSE (WebMVC) — không có Stdio Pollution
- **Logback**: Tất cả log redirect sang System.err
- **SafeSqlValidator**: Chỉ SELECT, tự động LIMIT 100

### RQ-04: LLMOps (Module 4 — Langfuse)
- **OpenTelemetry** → Langfuse Cloud (profile: cloud)
- **Sampling**: 100% requests được trace
- **Max Iterations**: 6 (chống vòng lặp vô hạn)

---

## Database

| Bảng | Mô tả |
|------|-------|
| `deliveries` | 12 đơn hàng mẫu (HN-01, SG-02, DN-03) |
| `incidents` | 2 phiếu sự cố mẫu |
| `vector_store` | Tự động tạo bởi Spring AI pgvector |

---

## Bảo mật

- **API Keys**: Không hardcode — dùng Environment Variables
- **SQL**: SafeSqlValidator → chỉ SELECT, LIMIT 100
- **MCP**: Read-only tools, không expose system tables
- **Logback**: System.err (không stdout) để bảo vệ MCP stream
