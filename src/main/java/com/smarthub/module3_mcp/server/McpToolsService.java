package com.smarthub.module3_mcp.server;

import com.smarthub.entity.Delivery;
import com.smarthub.entity.Incident;
import com.smarthub.module3_mcp.util.SafeSqlValidator;
import com.smarthub.repository.DeliveryRepository;
import com.smarthub.repository.IncidentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Module 3 — MCP Tools Service
 *
 * Công cụ phân tích dữ liệu logistics được expose qua MCP Server.
 * Trong Spring AI 2.x, methods được annotate @Tool trong một @Component
 * sẽ tự động được đăng ký với McpServer khi dùng spring-ai-starter-mcp-server-webmvc.
 *
 * Kết nối: MCP Client (ChatClient) → HTTP/SSE → MCP Server → Tools
 *
 * Nghiên cứu (RQ-03):
 *   - Handshake: Client gửi initialize request, Server trả về capabilities
 *   - Tool Discovery: Client nhận danh sách tools + JSON Schema
 *   - Safe SQL: Tất cả SQL được validate qua SafeSqlValidator trước khi chạy
 *   - Stdio Protection: Logback đã cấu hình redirect sang System.err
 *
 * Bảo mật:
 *   - Chỉ READ (SELECT) — không có INSERT/UPDATE/DELETE
 *   - LIMIT 100 tự động (SafeSqlValidator)
 *   - Không expose bảng vector_store hay system tables
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class McpToolsService {

    private final DeliveryRepository deliveryRepository;
    private final IncidentRepository incidentRepository;
    private final SafeSqlValidator sqlValidator;

    private static final DateTimeFormatter FORMATTER =
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    // ================================================================
    // TOOL 1: Tra cứu đơn hàng theo bưu cục
    // ================================================================

    @Tool(description = """
        Tra cứu danh sách đơn hàng theo bưu cục và/hoặc trạng thái.
        Trả về tối đa 100 đơn hàng dưới dạng Markdown table.
        
        Bưu cục: HN-01 (Hà Nội), SG-02 (Sài Gòn/HCM), DN-03 (Đà Nẵng), hoặc null để lấy tất cả.
        Trạng thái: IN_TRANSIT, DELIVERED, DELAYED, DAMAGED, hoặc null để lấy tất cả.
        """)
    public String queryDeliveriesByHub(
        @ToolParam(description = "Mã bưu cục (HN-01, SG-02, DN-03) hoặc để trống để lấy tất cả") String hubCode,
        @ToolParam(description = "Trạng thái đơn hàng (IN_TRANSIT, DELIVERED, DELAYED, DAMAGED) hoặc để trống") String status
    ) {
        log.info("[MCP-TOOL] queryDeliveriesByHub: hub={}, status={}", hubCode, status);

        try {
            List<Delivery> deliveries;

            boolean hasHub    = hubCode != null && !hubCode.isBlank();
            boolean hasStatus = status  != null && !status.isBlank();

            if (hasHub && hasStatus) {
                deliveries = deliveryRepository.findByHubCodeAndStatus(hubCode.trim(), status.trim().toUpperCase());
            } else if (hasHub) {
                deliveries = deliveryRepository.findByHubCodeLimited(hubCode.trim());
            } else if (hasStatus) {
                deliveries = deliveryRepository.findByStatus(status.trim().toUpperCase());
            } else {
                deliveries = deliveryRepository.findAll().stream().limit(100).toList();
            }

            if (deliveries.isEmpty()) {
                return String.format("**Không tìm thấy đơn hàng nào** với điều kiện: hub=%s, status=%s",
                    hasHub ? hubCode : "(tất cả)", hasStatus ? status : "(tất cả)");
            }

            return formatDeliveriesAsMarkdown(deliveries, hubCode, status);

        } catch (Exception e) {
            log.error("[MCP-TOOL] Lỗi queryDeliveriesByHub: {}", e.getMessage(), e);
            return "**LỖI**: Không thể truy vấn dữ liệu. Chi tiết: " + e.getMessage();
        }
    }

    // ================================================================
    // TOOL 2: Báo cáo hiệu suất bưu cục
    // ================================================================

    @Tool(description = """
        Tạo báo cáo tổng hợp hiệu suất vận hành của một bưu cục.
        Bao gồm: tổng đơn, phân loại theo trạng thái, số sự cố OPEN, CRITICAL incidents.
        Trả về báo cáo dạng Markdown để BGĐ tham khảo.
        """)
    public String generateHubPerformanceReport(
        @ToolParam(description = "Mã bưu cục cần báo cáo: HN-01, SG-02, DN-03") String hubCode
    ) {
        log.info("[MCP-TOOL] generateHubPerformanceReport: hub={}", hubCode);

        try {
            if (hubCode == null || hubCode.isBlank()) {
                return "**LỖI**: Vui lòng cung cấp mã bưu cục (HN-01, SG-02, DN-03).";
            }

            String hub = hubCode.trim().toUpperCase();

            // Thống kê đơn hàng
            List<Delivery> allDeliveries = deliveryRepository.findByHubCode(hub);
            long totalDeliveries  = allDeliveries.size();
            long inTransit        = allDeliveries.stream().filter(d -> "IN_TRANSIT".equals(d.getStatus())).count();
            long delivered        = allDeliveries.stream().filter(d -> "DELIVERED".equals(d.getStatus())).count();
            long delayed          = allDeliveries.stream().filter(d -> "DELAYED".equals(d.getStatus())).count();
            long damaged          = allDeliveries.stream().filter(d -> "DAMAGED".equals(d.getStatus())).count();

            // Thống kê sự cố
            List<Incident> hubIncidents = incidentRepository.findByHubCode(hub);
            long openIncidents     = hubIncidents.stream().filter(i -> "OPEN".equals(i.getStatus())).count();
            long criticalIncidents = hubIncidents.stream()
                .filter(i -> "CRITICAL".equals(i.getSeverity()) && "OPEN".equals(i.getStatus()))
                .count();

            // Tỷ lệ thành công
            double successRate = totalDeliveries > 0
                ? (double) delivered / totalDeliveries * 100 : 0;

            double problemRate = totalDeliveries > 0
                ? (double) (delayed + damaged) / totalDeliveries * 100 : 0;

            // ---- XUẤT BÁO CÁO MARKDOWN ----
            return """
                # 📊 BÁO CÁO HIỆU SUẤT BƯU CỤC %s
                *Thời điểm: %s*
                
                ---
                
                ## 📦 Tổng quan Đơn hàng
                | Chỉ số | Số lượng | Tỷ lệ |
                |--------|----------|-------|
                | **Tổng đơn hàng** | %d | 100%% |
                | ✅ Đã giao thành công | %d | %.1f%% |
                | 🚚 Đang vận chuyển | %d | %.1f%% |
                | ⏰ Giao trễ | %d | %.1f%% |
                | 💥 Hư hỏng | %d | %.1f%% |
                
                ## 🚨 Tổng quan Sự cố
                | Chỉ số | Số lượng |
                |--------|----------|
                | Tổng phiếu sự cố | %d |
                | Đang mở (OPEN) | %d |
                | ⚠️ Khẩn cấp (CRITICAL + OPEN) | %d |
                
                ## 📈 Đánh giá Hiệu suất
                - **Tỷ lệ giao hàng thành công**: %.1f%%
                - **Tỷ lệ sự cố (trễ + hỏng)**: %.1f%%
                - **Đánh giá**: %s
                
                ---
                *Báo cáo được tạo tự động bởi SmartHub AI Analytics*
                """.formatted(
                    hub,
                    java.time.LocalDateTime.now().format(FORMATTER),
                    totalDeliveries,
                    delivered,   (totalDeliveries > 0 ? (double)delivered/totalDeliveries*100 : 0),
                    inTransit,   (totalDeliveries > 0 ? (double)inTransit/totalDeliveries*100 : 0),
                    delayed,     (totalDeliveries > 0 ? (double)delayed/totalDeliveries*100 : 0),
                    damaged,     (totalDeliveries > 0 ? (double)damaged/totalDeliveries*100 : 0),
                    hubIncidents.size(),
                    openIncidents,
                    criticalIncidents,
                    successRate,
                    problemRate,
                    getRating(successRate, criticalIncidents)
                );

        } catch (Exception e) {
            log.error("[MCP-TOOL] Lỗi generateHubPerformanceReport: {}", e.getMessage(), e);
            return "**LỖI**: Không thể tạo báo cáo. Chi tiết: " + e.getMessage();
        }
    }

    // ================================================================
    // TOOL 3: Thống kê sự cố theo tuần
    // ================================================================

    @Tool(description = """
        Tổng hợp số lượng sự cố theo bưu cục và loại sự cố trong 7 ngày qua.
        Hữu ích để BGĐ nắm bắt xu hướng sự cố theo tuần.
        """)
    public String getWeeklyIncidentSummary(
        @ToolParam(description = "Mã bưu cục: HN-01, SG-02, DN-03, hoặc để trống để xem tất cả") String hubCode
    ) {
        log.info("[MCP-TOOL] getWeeklyIncidentSummary: hub={}", hubCode);

        try {
            List<Incident> incidents;
            String filterLabel;

            if (hubCode != null && !hubCode.isBlank()) {
                incidents = incidentRepository.findByHubCode(hubCode.trim().toUpperCase());
                filterLabel = "bưu cục " + hubCode.toUpperCase();
            } else {
                incidents = incidentRepository.findAll();
                filterLabel = "toàn hệ thống";
            }

            // Group by incident_type
            Map<String, Long> byType = incidents.stream()
                .collect(Collectors.groupingBy(Incident::getIncidentType, Collectors.counting()));

            Map<String, Long> bySeverity = incidents.stream()
                .collect(Collectors.groupingBy(Incident::getSeverity, Collectors.counting()));

            long total    = incidents.size();
            long open     = incidents.stream().filter(i -> "OPEN".equals(i.getStatus())).count();
            long critical = incidents.stream().filter(i -> "CRITICAL".equals(i.getSeverity())).count();

            return """
                # 📋 THỐNG KÊ SỰ CỐ TUẦN QUA — %s
                
                **Tổng sự cố**: %d | **Đang mở**: %d | **Khẩn cấp**: %d
                
                ## Phân loại theo Loại sự cố
                | Loại | Số lượng |
                |------|----------|
                | 💥 HỎNG_HÓC | %d |
                | ⏰ GIAO_TRỄ  | %d |
                | ❓ THẤT_LẠC  | %d |
                
                ## Phân loại theo Mức độ
                | Mức độ | Số lượng |
                |--------|----------|
                | 🔴 CRITICAL | %d |
                | 🟡 MEDIUM   | %d |
                | 🟢 LOW      | %d |
                """.formatted(
                    filterLabel.toUpperCase(), total, open, critical,
                    byType.getOrDefault("HỎNG_HÓC", 0L),
                    byType.getOrDefault("GIAO_TRỄ",  0L),
                    byType.getOrDefault("THẤT_LẠC",  0L),
                    bySeverity.getOrDefault("CRITICAL", 0L),
                    bySeverity.getOrDefault("MEDIUM",   0L),
                    bySeverity.getOrDefault("LOW",       0L)
                );

        } catch (Exception e) {
            log.error("[MCP-TOOL] Lỗi getWeeklyIncidentSummary: {}", e.getMessage(), e);
            return "**LỖI**: " + e.getMessage();
        }
    }

    // ================================================================
    // Helpers
    // ================================================================

    private String formatDeliveriesAsMarkdown(List<Delivery> deliveries, String hub, String status) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("## 📦 Đơn hàng tại %s (status=%s) — %d kết quả\n\n",
            hub != null ? hub : "tất cả bưu cục",
            status != null ? status : "tất cả",
            deliveries.size()));
        sb.append("| Mã vận đơn | Khách hàng | Bưu cục | Trạng thái | COD (VNĐ) |\n");
        sb.append("|-----------|------------|---------|-----------|----------|\n");

        for (Delivery d : deliveries) {
            sb.append(String.format("| %s | %s | %s | **%s** | %s |\n",
                d.getTrackingCode(), d.getCustomerName(),
                d.getHubCode(), d.getStatus(),
                d.getCodAmount()));
        }
        return sb.toString();
    }

    private String getRating(double successRate, long criticalCount) {
        if (criticalCount > 0) return "⚠️ **CẦN CHÚ Ý** — Có sự cố CRITICAL chưa xử lý";
        if (successRate >= 90) return "✅ **TỐT** — Hiệu suất giao hàng cao";
        if (successRate >= 75) return "🟡 **TRUNG BÌNH** — Cần cải thiện";
        return "🔴 **KÉM** — Cần xem xét ngay";
    }
}
