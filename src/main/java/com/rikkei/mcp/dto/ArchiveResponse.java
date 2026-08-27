package com.rikkei.mcp.dto;

/**
 * Kết quả trả về sau khi nén và dọn dẹp log.
 *
 * @param archiveFilePath    đường dẫn tuyệt đối của tệp .zip đã tạo
 * @param filesArchivedCount số file .log đã được nén
 * @param freedSpaceBytes    dung lượng ổ cứng được giải phóng (byte) sau khi xóa log gốc
 * @param status             trạng thái: SUCCESS / EMPTY / ERROR
 */
public record ArchiveResponse(
        String archiveFilePath,
        int filesArchivedCount,
        long freedSpaceBytes,
        String status
) {
}
