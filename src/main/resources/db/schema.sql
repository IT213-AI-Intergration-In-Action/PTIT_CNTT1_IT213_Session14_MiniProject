-- ============================================================
-- schema.sql — DDL cho SmartHub Logistics Database
-- PostgreSQL + pgvector extension
-- ============================================================
-- Ghi chú: Spring Boot chạy file này khi khởi động (spring.sql.init.mode=always)
-- Dùng IF NOT EXISTS để idempotent — an toàn khi restart app.
-- ============================================================

-- Kích hoạt pgvector extension (cần có quyền superuser lần đầu)
CREATE EXTENSION IF NOT EXISTS vector;

-- ============================================================
-- Bảng: deliveries
-- Mô tả: Quản lý thông tin đơn hàng và trạng thái vận chuyển.
--        Phục vụ Module 2 (Agent cập nhật status) và Module 3 (MCP truy vấn).
-- ============================================================
CREATE TABLE IF NOT EXISTS deliveries (
    id            BIGSERIAL     PRIMARY KEY,
    tracking_code VARCHAR(50)   UNIQUE NOT NULL,        -- Mã vận đơn: RK-2026-001
    customer_name VARCHAR(100)  NOT NULL,               -- Tên khách hàng
    hub_code      VARCHAR(20)   NOT NULL,               -- Mã bưu cục: HN-01, SG-02, DN-03
    status        VARCHAR(30)   NOT NULL                -- IN_TRANSIT | DELIVERED | DELAYED | DAMAGED
                  DEFAULT 'IN_TRANSIT',
    cod_amount    DECIMAL(12,2) DEFAULT 0,              -- Số tiền COD (VNĐ)
    created_at    TIMESTAMP     DEFAULT CURRENT_TIMESTAMP
);

-- Index để tăng tốc truy vấn theo hub_code và status (Module 3 MCP)
CREATE INDEX IF NOT EXISTS idx_deliveries_hub_code ON deliveries(hub_code);
CREATE INDEX IF NOT EXISTS idx_deliveries_status   ON deliveries(status);
CREATE INDEX IF NOT EXISTS idx_deliveries_tracking ON deliveries(tracking_code);

-- ============================================================
-- Bảng: incidents
-- Mô tả: Phiếu sự cố do AI Agent (Module 2) tự động tạo
--        khi phân tích phản ánh khách hàng.
-- ============================================================
CREATE TABLE IF NOT EXISTS incidents (
    id            BIGSERIAL    PRIMARY KEY,
    tracking_code VARCHAR(50)  NOT NULL,               -- Mã vận đơn phát sinh sự cố
    incident_type VARCHAR(50)  NOT NULL,               -- HỎNG_HÓC | GIAO_TRỄ | THẤT_LẠC
    hub_code      VARCHAR(20)  NOT NULL,               -- Bưu cục xảy ra sự cố
    severity      VARCHAR(20)  NOT NULL,               -- LOW | MEDIUM | CRITICAL
    description   TEXT         NOT NULL,               -- Mô tả chi tiết do AI bóc tách
    status        VARCHAR(30)  DEFAULT 'OPEN',         -- OPEN | IN_PROGRESS | RESOLVED
    created_at    TIMESTAMP    DEFAULT CURRENT_TIMESTAMP
);

-- Index để tăng tốc truy vấn theo status và hub_code
CREATE INDEX IF NOT EXISTS idx_incidents_status       ON incidents(status);
CREATE INDEX IF NOT EXISTS idx_incidents_hub_code     ON incidents(hub_code);
CREATE INDEX IF NOT EXISTS idx_incidents_tracking     ON incidents(tracking_code);
CREATE INDEX IF NOT EXISTS idx_incidents_severity     ON incidents(severity);

-- ============================================================
-- Bảng: vector_store (Spring AI PgVectorStore)
-- Mô tả: Lưu trữ các đoạn văn bản (chunks) và vector nhúng
--        phục vụ Module 1 (RAG Similarity Search)
-- ============================================================
DROP TABLE IF EXISTS vector_store CASCADE;

CREATE TABLE vector_store (
    id        UUID DEFAULT gen_random_uuid() PRIMARY KEY,
    content   TEXT,
    metadata  JSONB DEFAULT '{}',
    embedding vector(1024)
);

CREATE INDEX IF NOT EXISTS spring_ai_vector_index 
ON vector_store USING HNSW (embedding vector_cosine_ops);


