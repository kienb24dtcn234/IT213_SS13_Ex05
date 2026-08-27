package com.rikkei.mcp.config;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * Bọc một {@link ToolCallback} để ghi nhận Observability cho mỗi lần gọi tool:
 *  - tạo span riêng theo tên tool,
 *  - đo độ trễ (latency) từng tool call,
 *  - đánh dấu status = ERROR nếu tool ném ngoại lệ.
 */
public class TracingToolCallback implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(TracingToolCallback.class);

    private final ToolCallback delegate;
    private final Tracer tracer;

    public TracingToolCallback(ToolCallback delegate, Tracer tracer) {
        this.delegate = delegate;
        this.tracer = tracer;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        String toolName = delegate.getToolDefinition().name();
        Span span = tracer.nextSpan().name("tool." + toolName).start();
        long startNs = System.nanoTime();
        try (Tracer.SpanInScope ignored = tracer.withSpan(span)) {
            String result = (toolContext == null)
                    ? delegate.call(toolInput)
                    : delegate.call(toolInput, toolContext);
            span.tag("tool.status", "OK");
            return result;
        } catch (RuntimeException ex) {
            // Ghi nhận status ERROR khi tool thất bại.
            span.tag("tool.status", "ERROR");
            span.error(ex);
            log.error("[Trace] Tool {} thất bại: {}", toolName, ex.getMessage());
            throw ex;
        } finally {
            long latencyMs = (System.nanoTime() - startNs) / 1_000_000;
            span.tag("tool.latency_ms", String.valueOf(latencyMs));
            log.info("[Trace] tool={} latency={}ms", toolName, latencyMs);
            span.end();
        }
    }
}
