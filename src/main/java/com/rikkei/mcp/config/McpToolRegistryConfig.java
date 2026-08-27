package com.rikkei.mcp.config;

import com.rikkei.mcp.dto.ArchiveRequest;
import com.rikkei.mcp.dto.ArchiveResponse;
import io.micrometer.tracing.Tracer;
import io.modelcontextprotocol.client.McpSyncClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Gộp tool từ 2 MCP Server + Custom Tool nội bộ; đồng thời tạo phiên bản đã bọc Tracing
 * (tracedToolCallbacks) để đo latency/status từng tool call (LLMOps Observability - Bài 5).
 */
@Configuration
public class McpToolRegistryConfig {

    private static final Logger log = LoggerFactory.getLogger(McpToolRegistryConfig.class);

    @Bean
    public ToolCallback[] logisticsToolCallbacks(
            McpSyncClient postgresMcpClient,
            McpSyncClient filesystemMcpClient,
            Function<ArchiveRequest, ArchiveResponse> archiveOldLogsTool) {

        List<ToolCallback> allTools = new ArrayList<>();
        allTools.addAll(namespaced("postgres_",
                new SyncMcpToolCallbackProvider(postgresMcpClient).getToolCallbacks()));
        allTools.addAll(namespaced("fs_",
                new SyncMcpToolCallbackProvider(filesystemMcpClient).getToolCallbacks()));
        allTools.add(FunctionToolCallback
                .builder("archiveOldLogsTool", archiveOldLogsTool)
                .description("Nén các file .log cũ thành .zip và dọn dẹp ổ cứng")
                .inputType(ArchiveRequest.class)
                .build());

        log.info("=== Danh sách {} Tool được nạp ===", allTools.size());
        allTools.forEach(t -> log.info(" - {}", t.getToolDefinition().name()));
        return allTools.toArray(new ToolCallback[0]);
    }

    /** Bọc mỗi tool bằng lớp Tracing để đo latency/status từng tool call. */
    @Bean
    public ToolCallback[] tracedToolCallbacks(ToolCallback[] logisticsToolCallbacks, Tracer tracer) {
        ToolCallback[] traced = new ToolCallback[logisticsToolCallbacks.length];
        for (int i = 0; i < logisticsToolCallbacks.length; i++) {
            traced[i] = new TracingToolCallback(logisticsToolCallbacks[i], tracer);
        }
        return traced;
    }

    @Bean
    public ChatClient chatClient(ChatClient.Builder builder, ToolCallback[] logisticsToolCallbacks) {
        return builder.defaultTools(logisticsToolCallbacks).build();
    }

    private List<ToolCallback> namespaced(String prefix, ToolCallback[] callbacks) {
        List<ToolCallback> result = new ArrayList<>();
        for (ToolCallback cb : callbacks) {
            result.add(new NamespacedToolCallback(prefix, cb));
        }
        return result;
    }
}
