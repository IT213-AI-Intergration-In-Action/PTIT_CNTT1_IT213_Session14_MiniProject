package com.smarthub.module2_agent.controller;

import com.smarthub.module2_agent.dto.ChatRequest;
import com.smarthub.module2_agent.dto.ChatResponse;
import com.smarthub.module2_agent.service.OperationsAgentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Module 2 — Operations Controller
 *
 * API tiếp nhận phản ánh sự cố từ khách hàng bằng ngôn ngữ tự nhiên.
 * AI Agent tự động bóc tách thực thể và cập nhật CSDL.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/operations")
@RequiredArgsConstructor
@Tag(name = "Module 2 — Agent", description = "Điều phối sự cố tự động với AI Agent & Function Calling")
public class OperationsController {

    private final OperationsAgentService agentService;

    /**
     * Tiếp nhận và xử lý phản ánh sự cố từ khách hàng.
     *
     * Agent sẽ:
     * 1. Bóc tách 5 thực thể: trackingCode, incidentType, hubCode, severity, description
     * 2. Gọi createIncident tool để tạo phiếu sự cố
     * 3. Gọi updateDeliveryStatus tool để cập nhật trạng thái đơn hàng
     * 4. Trả về phản hồi thân thiện cho khách hàng
     */
    @PostMapping("/chat")
    @Operation(
        summary = "Tiếp nhận phản ánh sự cố từ khách hàng",
        description = """
            Gửi tin nhắn ngôn ngữ tự nhiên mô tả sự cố vận chuyển.
            AI Agent sẽ tự động:
            1. **Bóc tách thực thể**: mã vận đơn, loại sự cố, bưu cục, mức độ nghiêm trọng
            2. **Tạo phiếu sự cố** trong bảng `incidents`
            3. **Cập nhật trạng thái** đơn hàng trong bảng `deliveries`
            4. **Phản hồi** thân thiện cho khách hàng
            
            **Nguyên tắc phòng vệ (Zero Crash Policy):**
            Nếu mã vận đơn không tồn tại hoặc thông tin không đủ, Agent sẽ phản hồi lịch sự 
            thay vì throw exception.
            """,
        requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
            required = true,
            content = @Content(
                mediaType = "application/json",
                examples = {
                    @ExampleObject(
                        name = "Hỏng hóc nghiêm trọng",
                        value = """
                            {
                              "message": "Đơn RK-2026-001 của tôi gửi tuần trước bị ướt sũng hỏng đồ ở kho Hà Nội, đề nghị kiểm tra ngay",
                              "sessionId": "customer-session-001"
                            }
                            """
                    ),
                    @ExampleObject(
                        name = "Giao trễ",
                        value = """
                            {
                              "message": "Đơn hàng RK-2026-004 cam kết giao hôm qua nhưng giờ vẫn chưa thấy giao, bưu cục Sài Gòn"
                            }
                            """
                    )
                }
            )
        ),
        responses = {
            @ApiResponse(responseCode = "200", description = "Agent xử lý thành công"),
            @ApiResponse(responseCode = "400", description = "Tin nhắn không hợp lệ"),
            @ApiResponse(responseCode = "500", description = "Lỗi hệ thống AI")
        }
    )
    public ResponseEntity<ChatResponse> chat(@RequestBody ChatRequest request) {
        if (request.getMessage() == null || request.getMessage().isBlank()) {
            return ResponseEntity.badRequest().body(
                ChatResponse.builder()
                    .reply("Vui lòng mô tả sự cố của bạn để chúng tôi có thể hỗ trợ.")
                    .actionTaken("NO_ACTION")
                    .build()
            );
        }

        log.info("[OPS-API] Nhận phản ánh từ session={}: '{}'",
                request.getSessionId(), request.getMessage());

        ChatResponse response = agentService.processIncidentReport(request);
        return ResponseEntity.ok(response);
    }
}
