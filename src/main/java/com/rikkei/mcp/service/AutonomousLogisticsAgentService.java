package com.rikkei.mcp.service;

import com.rikkei.mcp.dto.AuditApiResponse;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Service điều phối Autonomous Incident Responder — liên kết toàn bộ thành phần Bài 1→4:
 * MCP Tools (postgres, filesystem), Custom archiveOldLogsTool, SafeSqlValidator, Loop Guard.
 *
 * <p>Chu trình khép kín 5 giai đoạn: Incident Ingestion → Data Sanitization → DB Audit →
 * Archival & Reporting → LLMOps Observability (span/metrics đẩy lên Langfuse qua OTel).</p>
 */
@Service
public class AutonomousLogisticsAgentService {

    private static final Logger log = LoggerFactory.getLogger(AutonomousLogisticsAgentService.class);

    private static final int MAX_ITERATIONS = 8;
    private static final int CRITICAL_DELAYED_THRESHOLD = 5;
    private static final BigDecimal CRITICAL_COD_THRESHOLD = new BigDecimal("10000000");

    public enum Severity {LOW, MEDIUM, CRITICAL}

    private final ChatModel chatModel;
    private final ToolCallingManager toolCallingManager;
    private final ToolCallback[] tracedToolCallbacks;
    private final Tracer tracer;

    public AutonomousLogisticsAgentService(ChatModel chatModel,
                                           ToolCallingManager toolCallingManager,
                                           ToolCallback[] tracedToolCallbacks,
                                           Tracer tracer) {
        this.chatModel = chatModel;
        this.toolCallingManager = toolCallingManager;
        this.tracedToolCallbacks = tracedToolCallbacks;
        this.tracer = tracer;
    }

    public AuditApiResponse respondToIncident(String postOfficeCode) {
        long start = System.currentTimeMillis();
        // Span gốc cho cả phiên (LLMOps Observability) — bao trọn Agent Loop.
        Span session = tracer.nextSpan().name("incident.response." + postOfficeCode).start();

        try (Tracer.SpanInScope ignored = tracer.withSpan(session)) {
            log.info("[Incident] Kích hoạt ứng phó cho {}", postOfficeCode);

            ToolCallingChatOptions options = ToolCallingChatOptions.builder()
                    .toolCallbacks(tracedToolCallbacks)           // tool đã bọc tracing
                    .internalToolExecutionEnabled(false)          // tự điều khiển loop
                    .build();

            List<Message> messages = new ArrayList<>();
            messages.add(new SystemMessage(buildSystemPrompt(postOfficeCode)));
            messages.add(new UserMessage("Phát hiện sự cố nghiêm trọng tại " + postOfficeCode
                    + ". Hãy chạy toàn bộ chu trình ứng phó 5 giai đoạn và xuất báo cáo."));

            Prompt prompt = new Prompt(messages, options);
            ChatResponse response = chatModel.call(prompt);

            long totalPromptTokens = 0;
            int iterations = 0;
            while (response.hasToolCalls() && iterations < MAX_ITERATIONS) {
                iterations++;
                totalPromptTokens += tokensOf(response);
                log.info("[Incident] Vòng {}/{} — {} tool call", iterations, MAX_ITERATIONS,
                        response.getResult().getOutput().getToolCalls().size());

                ToolExecutionResult tr = toolCallingManager.executeToolCalls(prompt, response);
                prompt = new Prompt(tr.conversationHistory(), options);
                response = chatModel.call(prompt);
            }
            totalPromptTokens += tokensOf(response);

            String aiSummary = response.getResult().getOutput().getText();
            int delayed = extractInt(aiSummary, "(\\d+)\\s*đơn");
            BigDecimal codError = new BigDecimal(String.valueOf(extractInt(aiSummary, "COD[^0-9]*(\\d+)")));

            Severity severity = classify(delayed, codError);
            session.tag("incident.severity", severity.name());
            session.tag("llm.total_prompt_tokens", String.valueOf(totalPromptTokens));
            log.info("[Incident] Phân loại severity={} (delayed={}, tokens={})",
                    severity, delayed, totalPromptTokens);

            long elapsed = System.currentTimeMillis() - start;
            return new AuditApiResponse(
                    postOfficeCode, delayed,
                    "C:/data/logistics/reports/CRITICAL_incident_audit.md",
                    severity == Severity.CRITICAL ? "CRITICAL_ARCHIVED" : "ARCHIVED",
                    elapsed, aiSummary);

        } catch (RuntimeException ex) {
            session.tag("session.status", "ERROR");
            session.error(ex);
            throw ex;
        } finally {
            session.end();
        }
    }

    /** Phân loại mức độ nghiêm trọng theo số đơn trễ và giá trị COD lỗi. */
    private Severity classify(int delayedOrders, BigDecimal codErrorValue) {
        if (delayedOrders > CRITICAL_DELAYED_THRESHOLD
                || codErrorValue.compareTo(CRITICAL_COD_THRESHOLD) > 0) {
            return Severity.CRITICAL;
        }
        if (delayedOrders > 0) {
            return Severity.MEDIUM;
        }
        return Severity.LOW;
    }

    private long tokensOf(ChatResponse response) {
        var usage = response.getMetadata().getUsage();
        return usage != null ? usage.getPromptTokens() : 0L;
    }

    private int extractInt(String text, String regex) {
        if (text == null) return 0;
        var m = java.util.regex.Pattern.compile(regex).matcher(text);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private String buildSystemPrompt(String code) {
        return """
                # VAI TRÒ
                Bạn là AI Autonomous Incident Responder của RikkeiExpress, tự động ứng phó sự cố logistics.

                # MỤC TIÊU
                Xử lý sự cố tại bưu cục %s theo chu trình khép kín, phân loại mức độ nghiêm trọng và xuất báo cáo.

                # CHU TRÌNH 5 GIAI ĐOẠN BẮT BUỘC
                1. Incident Ingestion: đọc log sự cố qua FileSystem MCP (fs_*): C:/data/logistics/logs/daily_incidents.log.
                2. Data Sanitization: chỉ dùng SELECT an toàn (qua SafeSqlValidator) và tên file hợp lệ (chống Path Traversal).
                3. DB Audit: gọi Postgres MCP (postgres_*) đối soát đơn DELAYED của %s và các giao dịch COD lỗi.
                4. Archival & Reporting: ghi báo cáo CRITICAL_incident_audit.md qua FileSystem MCP, rồi gọi archiveOldLogsTool nén log cũ.
                5. Observability: (hệ thống tự trace span/latency/token — bạn chỉ cần hoàn thành nghiệp vụ).

                # PHÂN LOẠI MỨC ĐỘ
                - CRITICAL nếu > 5 đơn trễ HOẶC tổng COD lỗi > 10.000.000 VNĐ → thêm mục "KHUYẾN NGHỊ HÀNH ĐỘNG KHẨN CẤP".
                - MEDIUM nếu có đơn trễ nhưng dưới ngưỡng; LOW nếu không có sự cố đáng kể.

                # RÀNG BUỘC AN TOÀN
                - Chỉ SELECT; không sửa/xóa dữ liệu. Không bịa số liệu.
                - Kết thúc bằng tóm tắt: số đơn trễ, tổng COD lỗi, mức severity, đường dẫn báo cáo.
                """.formatted(code, code);
    }
}
