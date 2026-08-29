package com.smarthub.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Entity: deliveries
 * Đơn hàng vận chuyển trong mạng lưới bưu cục RikkeiExpress.
 *
 * Phục vụ:
 *  - Module 2 (Agent): updateDeliveryStatusTool cập nhật status
 *  - Module 3 (MCP): McpToolsService truy vấn báo cáo hiệu suất
 */
@Entity
@Table(name = "deliveries")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class Delivery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Mã vận đơn duy nhất. Ví dụ: RK-2026-001 */
    @Column(name = "tracking_code", unique = true, nullable = false, length = 50)
    private String trackingCode;

    /** Tên khách hàng gửi/nhận hàng */
    @Column(name = "customer_name", nullable = false, length = 100)
    private String customerName;

    /** Mã bưu cục xử lý. Ví dụ: HN-01, SG-02, DN-03 */
    @Column(name = "hub_code", nullable = false, length = 20)
    private String hubCode;

    /**
     * Trạng thái vận chuyển:
     * IN_TRANSIT → đang vận chuyển
     * DELIVERED  → đã giao thành công
     * DELAYED    → giao trễ
     * DAMAGED    → hàng bị hỏng
     */
    @Column(name = "status", nullable = false, length = 30)
    private String status;

    /** Số tiền thu hộ COD (VNĐ). 0 nếu không có COD. */
    @Column(name = "cod_amount", precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal codAmount = BigDecimal.ZERO;

    @Column(name = "created_at", updatable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
