-- ============================================================
-- data.sql — Dữ liệu mẫu cho SmartHub
-- 12 đơn hàng mẫu trên 3 bưu cục: HN-01, SG-02, DN-03
-- Dùng INSERT ... ON CONFLICT DO NOTHING để idempotent
-- ============================================================

-- ============================================================
-- DELIVERIES — Đơn hàng vận chuyển
-- ============================================================
INSERT INTO deliveries (tracking_code, customer_name, hub_code, status, cod_amount) VALUES
    ('RK-2026-001', 'Nguyễn Văn An',      'HN-01', 'IN_TRANSIT', 350000)
ON CONFLICT (tracking_code) DO NOTHING;

INSERT INTO deliveries (tracking_code, customer_name, hub_code, status, cod_amount) VALUES
    ('RK-2026-002', 'Trần Thị Bích',      'HN-01', 'DELIVERED',  0)
ON CONFLICT (tracking_code) DO NOTHING;

INSERT INTO deliveries (tracking_code, customer_name, hub_code, status, cod_amount) VALUES
    ('RK-2026-003', 'Lê Minh Cường',      'HN-01', 'DELAYED',    480000)
ON CONFLICT (tracking_code) DO NOTHING;

INSERT INTO deliveries (tracking_code, customer_name, hub_code, status, cod_amount) VALUES
    ('RK-2026-004', 'Phạm Thị Dung',      'SG-02', 'IN_TRANSIT', 1200000)
ON CONFLICT (tracking_code) DO NOTHING;

INSERT INTO deliveries (tracking_code, customer_name, hub_code, status, cod_amount) VALUES
    ('RK-2026-005', 'Hoàng Văn Em',       'SG-02', 'DELIVERED',  0)
ON CONFLICT (tracking_code) DO NOTHING;

INSERT INTO deliveries (tracking_code, customer_name, hub_code, status, cod_amount) VALUES
    ('RK-2026-006', 'Vũ Thị Phương',      'SG-02', 'DAMAGED',    750000)
ON CONFLICT (tracking_code) DO NOTHING;

INSERT INTO deliveries (tracking_code, customer_name, hub_code, status, cod_amount) VALUES
    ('RK-2026-007', 'Đặng Minh Giang',    'SG-02', 'DELAYED',    920000)
ON CONFLICT (tracking_code) DO NOTHING;

INSERT INTO deliveries (tracking_code, customer_name, hub_code, status, cod_amount) VALUES
    ('RK-2026-008', 'Bùi Thị Hoa',        'DN-03', 'IN_TRANSIT', 280000)
ON CONFLICT (tracking_code) DO NOTHING;

INSERT INTO deliveries (tracking_code, customer_name, hub_code, status, cod_amount) VALUES
    ('RK-2026-009', 'Ngô Văn Khánh',      'DN-03', 'DELIVERED',  0)
ON CONFLICT (tracking_code) DO NOTHING;

INSERT INTO deliveries (tracking_code, customer_name, hub_code, status, cod_amount) VALUES
    ('RK-2026-010', 'Đinh Thị Lan',       'DN-03', 'IN_TRANSIT', 650000)
ON CONFLICT (tracking_code) DO NOTHING;

INSERT INTO deliveries (tracking_code, customer_name, hub_code, status, cod_amount) VALUES
    ('RK-2026-011', 'Lý Văn Mạnh',        'HN-01', 'DELAYED',    430000)
ON CONFLICT (tracking_code) DO NOTHING;

INSERT INTO deliveries (tracking_code, customer_name, hub_code, status, cod_amount) VALUES
    ('RK-2026-012', 'Mai Thị Nhi',        'DN-03', 'IN_TRANSIT', 190000)
ON CONFLICT (tracking_code) DO NOTHING;

-- ============================================================
-- INCIDENTS — Phiếu sự cố mẫu (do AI Agent tạo)
-- ============================================================
INSERT INTO incidents (tracking_code, incident_type, hub_code, severity, description, status) VALUES
    ('RK-2026-003',
     'GIAO_TRỄ',
     'HN-01',
     'MEDIUM',
     'Đơn hàng bị tắc tại bưu cục HN-01 do thời tiết xấu, dự kiến giao sau 24h.',
     'IN_PROGRESS')
ON CONFLICT DO NOTHING;

INSERT INTO incidents (tracking_code, incident_type, hub_code, severity, description, status) VALUES
    ('RK-2026-006',
     'HỎNG_HÓC',
     'SG-02',
     'CRITICAL',
     'Hàng hoá bị ướt nước trong quá trình vận chuyển tại kho SG-02. Cần kiểm tra bồi thường.',
     'OPEN')
ON CONFLICT DO NOTHING;
