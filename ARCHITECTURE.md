# Bài 5 — Autonomous Incident Responder & Tracing (Sơ đồ & Tracing)

## Phần 1 — Sơ đồ luồng tương tác (chu trình khép kín 5 giai đoạn)

```
┌────────────┐  POST /incident (postOfficeCode)
│ API Client │────────────────────────────────────────────┐
└────────────┘                                             │
                                                           ▼
                          ┌────────────────────────────────────────────┐
                          │   Spring AI ChatClient / ChatModel (Agent)   │
                          │   System Prompt: chu trình 5 giai đoạn        │
                          │   Loop Guard (maxIterations = 8)             │
                          └───┬───────────────┬───────────────┬─────────┘
   GĐ1 Incident Ingestion     │               │               │
   ─────────────────────►┌────▼─────────┐     │               │
                         │ FileSystem   │  đọc daily_incidents.log
                         │ MCP Server   │     │               │
                         └────┬─────────┘     │               │
   GĐ2 Data Sanitization      │ (SafeSqlValidator + Path check)│
   ────────────────────────────────────────► │               │
   GĐ3 DB Audit          ┌────▼─────────┐     │               │
   ─────────────────────►│ Postgres MCP │  đối soát đơn DELAYED + COD lỗi
                         │ Server       │     │               │
                         └────┬─────────┘     │               │
   GĐ4 Archival &             │               ▼               │
       Reporting         ┌────▼─────────┐ ┌───────────────┐   │
   ─────────────────────►│ FileSystem   │ │ Custom Archive│   │
                         │ ghi .md      │ │ Tool (.zip)   │   │
                         └──────────────┘ └───────────────┘   │
   GĐ5 LLMOps Observability                                   │
   ───────────────────────────────────────────────────►┌─────▼──────────────┐
        (span/latency/token mỗi tool call, status ERROR)│ Langfuse Tracing   │
                                                         │ Gateway (OTLP/OTel)│
                                                         └────────────────────┘
```

**Ranh giới:** API Client ⇄ ChatClient(Agent) ⇄ {Postgres MCP, FileSystem MCP, Custom Archive Tool}; mọi tool call được `TracingToolCallback` đo và đẩy trace lên Langfuse.

## Phần 2 — Service điều phối

`service/AutonomousLogisticsAgentService.java` liên kết Bài 1→4 và **Severity Classification**:
`> 5` đơn trễ **HOẶC** COD lỗi `> 10.000.000đ` → `CRITICAL` (thêm mục khuyến nghị khẩn cấp);
có đơn trễ dưới ngưỡng → `MEDIUM`; còn lại `LOW`.

## Phần 3 — Tracing / LLMOps

- `config/TracingToolCallback.java`: span `tool.<name>` mỗi tool call, đo `tool.latency_ms`, gắn `tool.status = OK/ERROR`.
- `AutonomousLogisticsAgentService`: span gốc `incident.response.<code>`, cộng dồn `llm.total_prompt_tokens`, gắn `incident.severity`.
- Bean `tracedToolCallbacks` bọc toàn bộ tool bằng lớp tracing.
- Cấu hình OTLP export lên Langfuse (application.yml):

```yaml
management:
  tracing:
    sampling:
      probability: 1.0
  otlp:
    tracing:
      endpoint: https://cloud.langfuse.com/api/public/otel/v1/traces
      headers:
        Authorization: "Basic <base64(publicKey:secretKey)>"
```

## Phần 4 — Minh chứng

Xem `CONVERSATION_LOG.md` (log console chu trình) và `CRITICAL_incident_audit.md` (báo cáo Agent tự sinh).
