package com.smarthub.module2_agent.dto;

import lombok.Builder;
import lombok.Data;

/**
 * Response DTO cho Agent chat API.
 */
@Data
@Builder
public class ChatResponse {

    /** Câu trả lời từ AI Agent */
    private String reply;

    /** Hành động đã thực thi: CREATE_INCIDENT, UPDATE_STATUS, NO_ACTION */
    private String actionTaken;

    /** ID sự cố nếu đã tạo mới */
    private Long incidentId;

    /** Mã vận đơn liên quan */
    private String trackingCode;

    /** Trạng thái mới của đơn hàng nếu đã cập nhật */
    private String newDeliveryStatus;

    /** Thông báo lỗi nếu có (ví dụ: tracking code không tồn tại) */
    private String errorMessage;
}
