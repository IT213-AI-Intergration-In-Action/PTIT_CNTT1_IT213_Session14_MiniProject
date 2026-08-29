package com.smarthub.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * Entity: incidents
 * Phiếu sự cố tự động được tạo bởi AI Agent (Module 2)
 * khi phân tích phản ánh khách hàng qua ngôn ngữ tự nhiên.
 *
 * Vòng đời:
 *   OPEN → IN_PROGRESS → RESOLVED
 */
@Entity
@Table(name = "incidents")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Mã vận đơn phát sinh sự cố */
    @Column(name = "tracking_code", nullable = false, length = 50)
    private String trackingCode;

    /**
     * Loại sự cố (do AI Agent bóc tách từ tin nhắn):
     * HỎNG_HÓC → hàng bị hư hỏng vật lý
     * GIAO_TRỄ  → giao hàng muộn hơn cam kết
     * THẤT_LẠC  → không tìm thấy đơn hàng
     */
    @Column(name = "incident_type", nullable = false, length = 50)
    private String incidentType;

    /** Mã bưu cục xảy ra sự cố */
    @Column(name = "hub_code", nullable = false, length = 20)
    private String hubCode;

    /**
     * Mức độ nghiêm trọng (do AI Agent đánh giá):
     * LOW      → ảnh hưởng nhỏ, không khẩn cấp
     * MEDIUM   → cần xử lý trong ngày
     * CRITICAL → khẩn cấp, cần xử lý ngay
     */
    @Column(name = "severity", nullable = false, length = 20)
    private String severity;

    /** Mô tả chi tiết sự cố — do AI Agent bóc tách và tổng hợp */
    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    /**
     * Trạng thái xử lý phiếu sự cố:
     * OPEN        → mới tạo, chưa xử lý
     * IN_PROGRESS → đang xử lý
     * RESOLVED    → đã giải quyết
     */
    @Column(name = "status", length = 30)
    @Builder.Default
    private String status = "OPEN";

    @Column(name = "created_at", updatable = false)
    @Builder.Default
    private LocalDateTime createdAt = LocalDateTime.now();

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (status == null) {
            status = "OPEN";
        }
    }
}
