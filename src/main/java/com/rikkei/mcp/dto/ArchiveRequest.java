package com.rikkei.mcp.dto;

/**
 * Tham số đầu vào cho Tool archiveOldLogsTool.
 *
 * @param logDirectoryPath thư mục chứa các file .log cần nén
 * @param archiveZipName   tên tệp .zip kết quả (ví dụ: logs-2026-08.zip)
 */
public record ArchiveRequest(
        String logDirectoryPath,
        String archiveZipName
) {
}
