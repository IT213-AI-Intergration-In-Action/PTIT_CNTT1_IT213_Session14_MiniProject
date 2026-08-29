package com.smarthub.repository;

import com.smarthub.entity.Incident;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface IncidentRepository extends JpaRepository<Incident, Long> {

    /** Tìm tất cả sự cố của một mã vận đơn */
    List<Incident> findByTrackingCode(String trackingCode);

    /** Tìm sự cố theo bưu cục */
    List<Incident> findByHubCode(String hubCode);

    /** Tìm sự cố theo trạng thái OPEN (chưa xử lý) */
    List<Incident> findByStatus(String status);

    /** Tìm sự cố CRITICAL chưa xử lý (Module 3 MCP báo cáo) */
    @Query("SELECT i FROM Incident i WHERE i.severity = 'CRITICAL' AND i.status = 'OPEN' ORDER BY i.createdAt DESC")
    List<Incident> findCriticalOpenIncidents();

    /** Đếm sự cố theo bưu cục + loại trong tuần qua */
    @Query(value = """
        SELECT COUNT(*) FROM incidents
        WHERE hub_code = :hubCode
          AND incident_type = :incidentType
          AND created_at >= NOW() - INTERVAL '7 days'
        """, nativeQuery = true)
    long countByHubCodeAndTypeLastWeek(@Param("hubCode") String hubCode,
                                        @Param("incidentType") String incidentType);
}
