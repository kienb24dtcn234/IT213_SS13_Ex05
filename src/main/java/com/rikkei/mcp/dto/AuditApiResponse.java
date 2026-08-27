package com.rikkei.mcp.dto;

/**
 * Kết quả trả về của phiên ứng phó sự cố.
 *
 * @param postOfficeCode     mã bưu cục
 * @param totalDelayedOrders tổng số đơn trễ
 * @param reportFilePath     đường dẫn báo cáo .md
 * @param archiveStatus      trạng thái nén log
 * @param executionTimeMs    thời gian xử lý (ms)
 * @param aiSummary          tóm tắt của AI Agent
 */
public record AuditApiResponse(
        String postOfficeCode,
        int totalDelayedOrders,
        String reportFilePath,
        String archiveStatus,
        long executionTimeMs,
        String aiSummary
) {
}
