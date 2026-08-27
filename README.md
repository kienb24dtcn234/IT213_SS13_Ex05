# Bài 5 — Autonomous Incident Responder & Tracing

Project **độc lập** cho Bài 5 (đã bao gồm sẵn các thành phần dùng lại từ Bài 3/4 để tự build được).
Hệ thống ứng phó sự cố khép kín + giám sát LLMOps.

## Cấu trúc

```
bai5-autonomous-incident-responder/
├── ARCHITECTURE.md               # sơ đồ luồng 5 giai đoạn + cấu hình tracing (Phần 1 & 3)
├── CRITICAL_incident_audit.md    # báo cáo Agent tự sinh (Phần 4)
├── CONVERSATION_LOG.md           # log console chu trình (Phần 4)
└── src/main/java/com/rikkei/mcp/
    ├── service/AutonomousLogisticsAgentService.java  # ⭐ điều phối + Severity Classification
    ├── config/TracingToolCallback.java               # ⭐ đo latency/status mỗi tool call
    ├── config/McpToolRegistryConfig.java             # logisticsToolCallbacks + tracedToolCallbacks
    ├── config/NamespacedToolCallback.java            # (dùng lại Bài 3)
    ├── tools/ArchiveTool.java                         # (dùng lại Bài 3)
    └── dto/ArchiveRequest.java, ArchiveResponse.java, AuditApiResponse.java
```

## 4 phần theo đề

1. **Sơ đồ luồng 5 giai đoạn** — trong `ARCHITECTURE.md`.
2. **Service điều phối** — `AutonomousLogisticsAgentService.java` + Severity (`>5` đơn trễ HOẶC COD lỗi `>10tr` → CRITICAL).
3. **Tracing/LLMOps** — `TracingToolCallback` (span/latency/status) + span gốc + token; cấu hình OTLP → Langfuse trong `ARCHITECTURE.md`.
4. **Minh chứng** — `CONVERSATION_LOG.md` + `CRITICAL_incident_audit.md`.

## Việc cần làm khi nộp

- **Chạy thật** → thay log & báo cáo mẫu bằng nội dung thực tế.
- Tên API Spring AI 1.0.x (`ToolCallingManager`, `Tracer`, `internalToolExecutionEnabled`) — điều chỉnh nếu phiên bản khác.
