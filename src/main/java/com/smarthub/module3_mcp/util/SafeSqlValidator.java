package com.smarthub.module3_mcp.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Module 3 — Safe SQL Validator
 *
 * Bộ lọc kiểm duyệt câu lệnh SQL trước khi thực thi.
 * Phòng vệ SQL Injection và các câu lệnh phá hoại từ AI-generated SQL.
 *
 * Nghiên cứu (RQ-03):
 *   Nguyên tắc an toàn:
 *   1. Whitelist: Chỉ cho phép lệnh SELECT
 *   2. Ép LIMIT: Tự động thêm LIMIT 100 nếu chưa có
 *   3. Blacklist: Từ chối tất cả lệnh DML/DDL nguy hiểm
 *   4. Schema protection: Từ chối truy cập system tables
 */
@Slf4j
@Component
public class SafeSqlValidator {

    /** Chỉ cho phép câu lệnh bắt đầu bằng SELECT */
    private static final Pattern ALLOWED_PATTERN =
        Pattern.compile("^\\s*SELECT\\s+.*", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /** Các từ khóa SQL nguy hiểm bị cấm tuyệt đối */
    private static final List<String> DANGEROUS_KEYWORDS = Arrays.asList(
        "DROP", "DELETE", "UPDATE", "INSERT", "ALTER", "CREATE",
        "TRUNCATE", "GRANT", "REVOKE", "EXEC", "EXECUTE", "CALL",
        "MERGE", "REPLACE", "LOAD", "IMPORT"
    );

    /** Ép giới hạn kết quả tối đa để tránh DDoS qua truy vấn lớn */
    private static final int MAX_LIMIT = 100;

    /** Các bảng hệ thống cần bảo vệ */
    private static final List<String> SYSTEM_TABLES = Arrays.asList(
        "information_schema", "pg_catalog", "pg_tables", "pg_roles",
        "pg_user", "vector_store"  // vector_store chỉ dùng nội bộ
    );

    /**
     * Kết quả validation với thông tin chi tiết.
     */
    public record ValidationResult(
        boolean valid,
        String sanitizedSql,
        String errorMessage
    ) {
        public static ValidationResult ok(String sql) {
            return new ValidationResult(true, sql, null);
        }

        public static ValidationResult reject(String reason) {
            return new ValidationResult(false, null, reason);
        }
    }

    /**
     * Validate và sanitize câu SQL do AI tạo ra.
     *
     * @param sql Câu SQL cần kiểm tra
     * @return ValidationResult: valid=true + sanitizedSql, hoặc valid=false + errorMessage
     */
    public ValidationResult validate(String sql) {
        if (sql == null || sql.isBlank()) {
            return ValidationResult.reject("Câu SQL không được để trống.");
        }

        String trimmedSql = sql.trim();
        log.debug("[SQL-VALIDATOR] Kiểm tra: {}", trimmedSql);

        // ---- KIỂM TRA 1: Chỉ cho phép SELECT ----
        if (!ALLOWED_PATTERN.matcher(trimmedSql).matches()) {
            log.warn("[SQL-VALIDATOR] 🚫 Từ chối: Không phải SELECT statement. SQL: {}", trimmedSql);
            return ValidationResult.reject(
                "CHỈ ĐƯỢC PHÉP thực thi câu lệnh SELECT. " +
                "Các lệnh DML (INSERT/UPDATE/DELETE) và DDL (CREATE/DROP/ALTER) bị cấm tuyệt đối.");
        }

        // ---- KIỂM TRA 2: Tìm kiếm từ khóa nguy hiểm trong toàn bộ câu SQL ----
        String upperSql = trimmedSql.toUpperCase();
        for (String keyword : DANGEROUS_KEYWORDS) {
            // Dùng word boundary để tránh false positive (ví dụ: "DELETED" chứa "DELETE")
            Pattern keywordPattern = Pattern.compile(
                "\\b" + keyword + "\\b",
                Pattern.CASE_INSENSITIVE
            );
            if (keywordPattern.matcher(trimmedSql).find()) {
                log.warn("[SQL-VALIDATOR] 🚫 Phát hiện từ khóa nguy hiểm: {} trong SQL: {}",
                        keyword, trimmedSql);
                return ValidationResult.reject(
                    String.format("Phát hiện từ khóa nguy hiểm '%s' trong câu SQL. " +
                        "Chỉ được phép truy vấn đọc (SELECT) không có side effects.", keyword));
            }
        }

        // ---- KIỂM TRA 3: Bảo vệ system tables ----
        for (String sysTable : SYSTEM_TABLES) {
            if (upperSql.contains(sysTable.toUpperCase())) {
                log.warn("[SQL-VALIDATOR] 🚫 Truy cập bảng hệ thống bị cấm: {}", sysTable);
                return ValidationResult.reject(
                    String.format("Không được phép truy cập bảng hệ thống '%s'. " +
                        "Chỉ được phép query các bảng nghiệp vụ: deliveries, incidents.", sysTable));
            }
        }

        // ---- KIỂM TRA 4: Ngăn subquery injection (kiểm tra dấu ;) ----
        if (trimmedSql.contains(";") &&
            trimmedSql.indexOf(";") < trimmedSql.length() - 1) {
            log.warn("[SQL-VALIDATOR] 🚫 Phát hiện multiple statements (;)");
            return ValidationResult.reject(
                "Không cho phép nhiều câu lệnh trong một request (phát hiện dấu ';').");
        }

        // ---- BƯỚC SANITIZE: Ép LIMIT 100 nếu chưa có ----
        String sanitized = enforceLimit(trimmedSql);

        log.info("[SQL-VALIDATOR] ✅ SQL hợp lệ sau sanitize: {}", sanitized);
        return ValidationResult.ok(sanitized);
    }

    /**
     * Tự động thêm hoặc giảm LIMIT xuống MAX_LIMIT (100).
     * Bảo vệ hệ thống khỏi truy vấn trả về quá nhiều dữ liệu.
     */
    private String enforceLimit(String sql) {
        String upperSql = sql.toUpperCase();

        // Tìm LIMIT hiện tại bằng regex
        Pattern limitPattern = Pattern.compile(
            "\\bLIMIT\\s+(\\d+)",
            Pattern.CASE_INSENSITIVE
        );
        java.util.regex.Matcher matcher = limitPattern.matcher(sql);

        if (matcher.find()) {
            int existingLimit = Integer.parseInt(matcher.group(1));
            if (existingLimit > MAX_LIMIT) {
                // Giảm limit về MAX_LIMIT
                String result = sql.replaceFirst(
                    "(?i)\\bLIMIT\\s+\\d+",
                    "LIMIT " + MAX_LIMIT
                );
                log.debug("[SQL-VALIDATOR] Giảm LIMIT {} → {}", existingLimit, MAX_LIMIT);
                return result;
            }
            // LIMIT hợp lệ, giữ nguyên
            return sql;
        } else {
            // Không có LIMIT → thêm LIMIT 100
            // Xử lý trường hợp có trailing semicolon
            String cleanSql = sql.endsWith(";") ? sql.substring(0, sql.length() - 1) : sql;
            log.debug("[SQL-VALIDATOR] Thêm LIMIT {}", MAX_LIMIT);
            return cleanSql + " LIMIT " + MAX_LIMIT;
        }
    }
}
