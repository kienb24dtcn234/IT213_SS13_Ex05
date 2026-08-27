package com.rikkei.mcp.config;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * Bọc một {@link ToolCallback} và gắn tiền tố namespace vào tên tool (ví dụ: postgres_query).
 * Giải pháp chống xung đột tên (Tool Name Collision) khi nhiều MCP Server có tool trùng tên.
 */
public class NamespacedToolCallback implements ToolCallback {

    private final ToolCallback delegate;
    private final ToolDefinition namespacedDefinition;

    public NamespacedToolCallback(String prefix, ToolCallback delegate) {
        this.delegate = delegate;
        ToolDefinition original = delegate.getToolDefinition();
        this.namespacedDefinition = DefaultToolDefinition.builder()
                .name(prefix + original.name())      // gắn tiền tố namespace
                .description(original.description())
                .inputSchema(original.inputSchema())
                .build();
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return namespacedDefinition;
    }

    @Override
    public String call(String toolInput) {
        return delegate.call(toolInput);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        return delegate.call(toolInput, toolContext);
    }
}
