package com.rikkei.mcp.tools;

import com.rikkei.mcp.dto.ArchiveRequest;
import com.rikkei.mcp.dto.ArchiveResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Description;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Custom Tool nội bộ: nén các file .log cũ thành 1 tệp .zip rồi xóa log gốc để giải phóng ổ cứng.
 *
 * <p>Khai báo dưới dạng {@code @Bean Function<ArchiveRequest, ArchiveResponse>}; tên bean
 * ("archiveOldLogsTool") chính là tên function mà LLM sẽ gọi. {@link Description} cung cấp
 * mô tả để model biết khi nào nên dùng.</p>
 */
@Configuration
public class ArchiveTool {

    private static final Logger log = LoggerFactory.getLogger(ArchiveTool.class);
    private static final Path ARCHIVE_DIR = Path.of("C:/data/logistics/archives");

    @Bean
    @Description("Nén toàn bộ file .log cũ trong một thư mục thành tệp .zip và xóa log gốc để giải phóng ổ cứng")
    public Function<ArchiveRequest, ArchiveResponse> archiveOldLogsTool() {
        return request -> {
            Path logDir = Path.of(request.logDirectoryPath());
            try {
                if (!Files.isDirectory(logDir)) {
                    log.warn("[archiveOldLogsTool] Thư mục không tồn tại: {}", logDir);
                    return new ArchiveResponse(null, 0, 0L, "ERROR: thư mục không tồn tại");
                }

                // Thu thập các file .log.
                List<Path> logFiles;
                try (var stream = Files.list(logDir)) {
                    logFiles = stream
                            .filter(Files::isRegularFile)
                            .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".log"))
                            .toList();
                }

                if (logFiles.isEmpty()) {
                    log.info("[archiveOldLogsTool] Không có file .log nào trong {}", logDir);
                    return new ArchiveResponse(null, 0, 0L, "EMPTY: không có file .log");
                }

                Files.createDirectories(ARCHIVE_DIR);
                Path zipPath = ARCHIVE_DIR.resolve(request.archiveZipName());

                long freedBytes = 0L;
                int count = 0;

                // Nén tất cả .log vào 1 zip.
                try (OutputStream fos = Files.newOutputStream(zipPath);
                     ZipOutputStream zos = new ZipOutputStream(fos)) {
                    for (Path logFile : logFiles) {
                        long size = Files.size(logFile);
                        zos.putNextEntry(new ZipEntry(logFile.getFileName().toString()));
                        Files.copy(logFile, zos);
                        zos.closeEntry();
                        freedBytes += size;
                        count++;
                    }
                }

                // Xóa log gốc sau khi đã nén thành công.
                List<String> failedDeletes = new ArrayList<>();
                for (Path logFile : logFiles) {
                    try {
                        Files.delete(logFile);
                    } catch (IOException e) {
                        failedDeletes.add(logFile.getFileName().toString());
                    }
                }
                if (!failedDeletes.isEmpty()) {
                    log.warn("[archiveOldLogsTool] Không xóa được {} file: {}", failedDeletes.size(), failedDeletes);
                }

                log.info("[archiveOldLogsTool] Đã nén {} file -> {} (giải phóng {} bytes)",
                        count, zipPath, freedBytes);
                return new ArchiveResponse(zipPath.toString(), count, freedBytes, "SUCCESS");

            } catch (IOException e) {
                log.error("[archiveOldLogsTool] Lỗi IO khi nén log: {}", e.getMessage(), e);
                return new ArchiveResponse(null, 0, 0L, "ERROR: " + e.getMessage());
            }
        };
    }
}
