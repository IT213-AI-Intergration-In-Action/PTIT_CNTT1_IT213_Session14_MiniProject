package com.smarthub.module2_agent.dto;

import lombok.Data;

/**
 * Input DTO cho createIncident Tool.
 *
 * LLM sẽ điền vào các trường này từ tin nhắn ngôn ngữ tự nhiên của khách hàng.
 * JSON Schema của class này được tự động tạo bởi Spring AI để gửi cho LLM.
 *
 * Ví dụ tin nhắn → bóc tách:
 * "Đơn RK-2026-001 bị ướt hỏng ở kho Hà Nội, nghiêm trọng" →
 *   trackingCode  = "RK-2026-001"
 *   incidentType  = "HỎNG_HÓC"
 *   hubCode       = "HN-01"
 *   severity      = "CRITICAL"
 *   description   = "Đơn hàng bị ướt nước, hàng hóa hư hỏng tại kho Hà Nội"
 */
@Data
public class CreateIncidentInput {

    /** Mã vận đơn (bắt buộc). Dạng: RK-YYYY-NNN */
    private String trackingCode;

    /**
     * Loại sự cố (bắt buộc). Các giá trị hợp lệ:
     * - HỎNG_HÓC: hàng hóa bị hư hỏng vật lý
     * - GIAO_TRỄ: giao hàng muộn hơn cam kết
     * - THẤT_LẠC: không tìm thấy đơn hàng
     */
    private String incidentType;

    /** Mã bưu cục xảy ra sự cố (bắt buộc). Ví dụ: HN-01, SG-02, DN-03 */
    private String hubCode;

    /**
     * Mức độ nghiêm trọng (bắt buộc). Các giá trị hợp lệ:
     * - LOW: ảnh hưởng nhỏ, không khẩn cấp
     * - MEDIUM: cần xử lý trong ngày làm việc
     * - CRITICAL: khẩn cấp, cần xử lý ngay lập tức
     */
    private String severity;

    /** Mô tả chi tiết sự cố do AI bóc tách từ tin nhắn (bắt buộc) */
    private String description;
}
