package com.smarthub.module2_agent.tools;

import com.smarthub.entity.Delivery;
import com.smarthub.entity.Incident;
import com.smarthub.module2_agent.dto.CreateIncidentInput;
import com.smarthub.module2_agent.dto.UpdateDeliveryInput;
import com.smarthub.repository.DeliveryRepository;
import com.smarthub.repository.IncidentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.Set;

/**
 * Module 2 — Logistics Tool Service
 *
 * Định nghĩa các Java Tools được AI Agent gọi để tương tác với CSDL.
 * Sử dụng @Tool annotation (Spring AI 2.x) để tự động sinh JSON Schema
 * gửi cho LLM — LLM dùng schema để biết khi nào và cách gọi tool đúng.
 *
 * Nghiên cứu (RQ-02):
 *   - Parameter Extraction: LLM bóc tách thực thể từ ngôn ngữ tự nhiên
 *   - Tool Design: @Description rõ ràng giúp LLM không nhầm tool
 *   - Defensive Programming: Zero Crash Policy — bắt tất cả ngoại lệ
 *
 * Nghiên cứu (RQ-04):
 *   - Max iterations được cấu hình ở OperationsAgentService (≤6)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LogisticsToolService {

    private final DeliveryRepository deliveryRepository;
    private final IncidentRepository incidentRepository;

    /** Các loại sự cố hợp lệ */
    private static final Set<String> VALID_INCIDENT_TYPES =
        Set.of("HỎNG_HÓC", "GIAO_TRỄ", "THẤT_LẠC");

    /** Các mức độ nghiêm trọng hợp lệ */
    private static final Set<String> VALID_SEVERITIES =
        Set.of("LOW", "MEDIUM", "CRITICAL");

    /** Các trạng thái đơn hàng hợp lệ */
    private static final Set<String> VALID_STATUSES =
        Set.of("IN_TRANSIT", "DELIVERED", "DELAYED", "DAMAGED");

    // ================================================================
    // TOOL 1: createIncident
    // ================================================================

    /**
     * Tạo phiếu sự cố mới trong CSDL khi AI Agent nhận diện được sự cố
     * từ phản ánh của khách hàng.
     *
     * LLM cần bóc tách đủ 5 trường trước khi gọi tool này:
     *   trackingCode, incidentType, hubCode, severity, description
     */
    @Tool(description = """
        Tạo phiếu sự cố mới trong hệ thống khi khách hàng phản ánh vấn đề với đơn hàng.
        Gọi tool này SAU KHI đã xác định đầy đủ: mã vận đơn, loại sự cố, bưu cục, mức độ nghiêm trọng và mô tả.
        
        Loại sự cố hợp lệ: HỎNG_HÓC (hàng hư hỏng), GIAO_TRỄ (giao muộn), THẤT_LẠC (mất hàng).
        Mức độ nghiêm trọng: LOW (nhỏ), MEDIUM (trung bình), CRITICAL (khẩn cấp).
        Bưu cục: HN-01 (Hà Nội), SG-02 (Sài Gòn), DN-03 (Đà Nẵng) — suy luận từ ngữ cảnh.
        
        Trả về ID phiếu sự cố nếu thành công, hoặc thông báo lỗi có cấu trúc nếu thất bại.
        """)
    public String createIncident(
        @ToolParam(description = "Mã vận đơn. Định dạng: RK-YYYY-NNN (ví dụ: RK-2026-001)") String trackingCode,
        @ToolParam(description = "Loại sự cố: HỎNG_HÓC | GIAO_TRỄ | THẤT_LẠC") String incidentType,
        @ToolParam(description = "Mã bưu cục nơi xảy ra sự cố: HN-01 | SG-02 | DN-03") String hubCode,
        @ToolParam(description = "Mức độ nghiêm trọng: LOW | MEDIUM | CRITICAL") String severity,
        @ToolParam(description = "Mô tả chi tiết sự cố do AI bóc tách từ tin nhắn khách hàng") String description
    ) {
        log.info("[TOOL-createIncident] Gọi: tracking={}, type={}, hub={}, severity={}",
                trackingCode, incidentType, hubCode, severity);

        try {
            // ---- DEFENSIVE VALIDATION ----
            if (trackingCode == null || trackingCode.isBlank()) {
                return "LỖI: Mã vận đơn không được để trống. Hãy yêu cầu khách hàng cung cấp mã vận đơn.";
            }

            // Kiểm tra đơn hàng tồn tại trong CSDL
            Optional<Delivery> delivery = deliveryRepository.findByTrackingCode(trackingCode.trim());
            if (delivery.isEmpty()) {
                return String.format(
                    "LỖI: Không tìm thấy đơn hàng với mã '%s' trong hệ thống. " +
                    "Vui lòng kiểm tra lại mã vận đơn hoặc liên hệ bộ phận hỗ trợ.",
                    trackingCode);
            }

            // Validate loại sự cố
            String normalizedType = incidentType != null ? incidentType.trim().toUpperCase() : "";
            if (!VALID_INCIDENT_TYPES.contains(normalizedType)) {
                return String.format(
                    "LỖI: Loại sự cố '%s' không hợp lệ. Các loại được chấp nhận: %s",
                    incidentType, VALID_INCIDENT_TYPES);
            }

            // Validate mức độ nghiêm trọng
            String normalizedSeverity = severity != null ? severity.trim().toUpperCase() : "";
            if (!VALID_SEVERITIES.contains(normalizedSeverity)) {
                return String.format(
                    "LỖI: Mức độ nghiêm trọng '%s' không hợp lệ. Các giá trị được chấp nhận: %s",
                    severity, VALID_SEVERITIES);
            }

            // ---- TẠO PHIẾU SỰ CỐ ----
            Incident incident = Incident.builder()
                .trackingCode(trackingCode.trim())
                .incidentType(normalizedType)
                .hubCode(hubCode != null ? hubCode.trim() : delivery.get().getHubCode())
                .severity(normalizedSeverity)
                .description(description != null ? description.trim() :
                    "Sự cố được ghi nhận từ phản ánh khách hàng.")
                .status("OPEN")
                .build();

            Incident saved = incidentRepository.save(incident);

            log.info("[TOOL-createIncident] ✅ Tạo thành công phiếu sự cố ID={} cho tracking={}",
                    saved.getId(), trackingCode);

            return String.format(
                "THÀNH CÔNG: Đã tạo phiếu sự cố #%d cho đơn hàng %s. " +
                "Loại: %s | Mức độ: %s | Trạng thái: OPEN. " +
                "Đội vận hành sẽ xử lý trong thời gian sớm nhất.",
                saved.getId(), trackingCode, normalizedType, normalizedSeverity);

        } catch (Exception e) {
            // ZERO CRASH POLICY — bắt tất cả exception, không để ứng dụng crash
            log.error("[TOOL-createIncident] ❌ Lỗi không mong đợi: {}", e.getMessage(), e);
            return "LỖI HỆ THỐNG: Không thể tạo phiếu sự cố lúc này. " +
                   "Vui lòng thử lại sau hoặc liên hệ kỹ thuật viên. Chi tiết: " + e.getMessage();
        }
    }

    // ================================================================
    // TOOL 2: updateDeliveryStatus
    // ================================================================

    /**
     * Cập nhật trạng thái đơn hàng trong CSDL.
     * Thường được gọi SAU khi createIncident để đồng bộ trạng thái.
     *
     * Ví dụ:
     *   HỎNG_HÓC → cập nhật status = DAMAGED
     *   GIAO_TRỄ → cập nhật status = DELAYED
     */
    @Tool(description = """
        Cập nhật trạng thái đơn hàng trong cơ sở dữ liệu.
        Gọi tool này SAU KHI đã tạo phiếu sự cố (createIncident) để đồng bộ trạng thái.
        
        Quy tắc ánh xạ:
        - HỎNG_HÓC → newStatus = DAMAGED
        - GIAO_TRỄ  → newStatus = DELAYED
        - THẤT_LẠC  → newStatus = DELAYED (tạm thời)
        
        Trả về kết quả cập nhật hoặc thông báo lỗi có cấu trúc nếu thất bại.
        """)
    public String updateDeliveryStatus(
        @ToolParam(description = "Mã vận đơn cần cập nhật trạng thái") String trackingCode,
        @ToolParam(description = "Trạng thái mới: DAMAGED | DELAYED | IN_TRANSIT | DELIVERED") String newStatus,
        @ToolParam(description = "Ghi chú bổ sung về lý do thay đổi (tuỳ chọn)") String note
    ) {
        log.info("[TOOL-updateDeliveryStatus] Gọi: tracking={}, newStatus={}", trackingCode, newStatus);

        try {
            // ---- DEFENSIVE VALIDATION ----
            if (trackingCode == null || trackingCode.isBlank()) {
                return "LỖI: Mã vận đơn không được để trống.";
            }

            String normalizedStatus = newStatus != null ? newStatus.trim().toUpperCase() : "";
            if (!VALID_STATUSES.contains(normalizedStatus)) {
                return String.format(
                    "LỖI: Trạng thái '%s' không hợp lệ. Các trạng thái được chấp nhận: %s",
                    newStatus, VALID_STATUSES);
            }

            // Kiểm tra đơn hàng tồn tại
            Optional<Delivery> optDelivery = deliveryRepository.findByTrackingCode(trackingCode.trim());
            if (optDelivery.isEmpty()) {
                return String.format(
                    "LỖI: Không tìm thấy đơn hàng '%s' trong hệ thống. " +
                    "Không thể cập nhật trạng thái.", trackingCode);
            }

            // ---- CẬP NHẬT TRẠNG THÁI ----
            Delivery delivery = optDelivery.get();
            String oldStatus = delivery.getStatus();
            delivery.setStatus(normalizedStatus);
            deliveryRepository.save(delivery);

            log.info("[TOOL-updateDeliveryStatus] ✅ Cập nhật thành công: {} → {}→{}",
                    trackingCode, oldStatus, normalizedStatus);

            return String.format(
                "THÀNH CÔNG: Đã cập nhật trạng thái đơn hàng %s từ [%s] sang [%s]. %s",
                trackingCode, oldStatus, normalizedStatus,
                note != null && !note.isBlank() ? "Ghi chú: " + note : "");

        } catch (Exception e) {
            // ZERO CRASH POLICY
            log.error("[TOOL-updateDeliveryStatus] ❌ Lỗi: {}", e.getMessage(), e);
            return "LỖI HỆ THỐNG: Không thể cập nhật trạng thái đơn hàng. Chi tiết: " + e.getMessage();
        }
    }

    // ================================================================
    // TOOL 3: getDeliveryStatus (READ ONLY — không mutate CSDL)
    // ================================================================

    /**
     * Tra cứu trạng thái đơn hàng hiện tại (read-only).
     * Agent dùng tool này khi cần xác nhận thông tin trước khi hành động.
     */
    @Tool(description = """
        Tra cứu thông tin và trạng thái hiện tại của một đơn hàng.
        Dùng tool này trước khi tạo sự cố để xác nhận đơn hàng tồn tại và lấy thông tin bưu cục.
        Trả về thông tin đơn hàng hoặc thông báo không tìm thấy.
        """)
    public String getDeliveryStatus(
        @ToolParam(description = "Mã vận đơn cần tra cứu") String trackingCode
    ) {
        log.info("[TOOL-getDeliveryStatus] Tra cứu: {}", trackingCode);

        try {
            if (trackingCode == null || trackingCode.isBlank()) {
                return "LỖI: Cần cung cấp mã vận đơn để tra cứu.";
            }

            return deliveryRepository.findByTrackingCode(trackingCode.trim())
                .map(d -> String.format(
                    "Đơn hàng %s: Khách hàng=%s | Bưu cục=%s | Trạng thái=%s | COD=%s VNĐ",
                    d.getTrackingCode(), d.getCustomerName(),
                    d.getHubCode(), d.getStatus(),
                    d.getCodAmount()))
                .orElse(String.format(
                    "Không tìm thấy đơn hàng với mã '%s'. Vui lòng kiểm tra lại.", trackingCode));

        } catch (Exception e) {
            log.error("[TOOL-getDeliveryStatus] ❌ Lỗi: {}", e.getMessage(), e);
            return "LỖI HỆ THỐNG: Không thể tra cứu đơn hàng. Chi tiết: " + e.getMessage();
        }
    }
}
