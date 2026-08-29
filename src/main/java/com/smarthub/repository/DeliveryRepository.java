package com.smarthub.repository;

import com.smarthub.entity.Delivery;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DeliveryRepository extends JpaRepository<Delivery, Long> {

    /** Tìm đơn hàng theo mã vận đơn */
    Optional<Delivery> findByTrackingCode(String trackingCode);

    /** Tìm đơn hàng theo bưu cục */
    List<Delivery> findByHubCode(String hubCode);

    /** Tìm đơn hàng theo bưu cục + trạng thái (Module 3 MCP) */
    List<Delivery> findByHubCodeAndStatus(String hubCode, String status);

    /** Tìm đơn hàng theo trạng thái */
    List<Delivery> findByStatus(String status);

    /** Đếm số đơn hàng theo bưu cục (báo cáo Module 3) */
    long countByHubCode(String hubCode);

    /** Đếm số đơn hàng bị trễ hoặc hỏng theo bưu cục */
    @Query("SELECT COUNT(d) FROM Delivery d WHERE d.hubCode = :hubCode AND d.status IN ('DELAYED', 'DAMAGED')")
    long countProblematicByHubCode(@Param("hubCode") String hubCode);

    /** Lấy tất cả đơn hàng theo bưu cục với giới hạn (Module 3 MCP safe query) */
    @Query(value = "SELECT * FROM deliveries WHERE hub_code = :hubCode LIMIT 100", nativeQuery = true)
    List<Delivery> findByHubCodeLimited(@Param("hubCode") String hubCode);
}
