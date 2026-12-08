package com.aegisgate.trade.management.analytics;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/requests/export")
public class RequestExportController {
  private final RequestLogMapper logs;

  public RequestExportController(RequestLogMapper logs) {
    this.logs = logs;
  }

  @GetMapping
  public void export(
      @RequestParam(defaultValue = "7") int days,
      @RequestParam(required = false) String model,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) Long tenantId,
      HttpServletResponse response)
      throws IOException {
    var rows = logs.list(RequestFilter.of(days, model, status, tenantId), Long.MAX_VALUE, 10000);
    response.setContentType("text/csv;charset=UTF-8");
    response.setHeader("Content-Disposition", "attachment; filename=aegisgate-requests.csv");
    CSVFormat format =
        CSVFormat.DEFAULT
            .builder()
            .setHeader(
                "request_id",
                "tenant_id",
                "model",
                "channel",
                "status",
                "input_tokens",
                "output_tokens",
                "cost_usd",
                "latency_ms",
                "created_at")
            .get();
    try (CSVPrinter printer = new CSVPrinter(response.getWriter(), format)) {
      for (RequestLog row : rows) write(printer, row);
    }
  }

  private void write(CSVPrinter printer, RequestLog row) throws IOException {
    printer.printRecord(
        safe(row.requestId()),
        row.tenantId(),
        safe(row.modelName()),
        safe(row.upstreamNode()),
        row.status(),
        row.promptTokens(),
        row.completionTokens(),
        row.costAmount().toPlainString(),
        row.latencyMs(),
        row.createdAt());
  }

  static String safe(String value) {
    String trimmed = value.stripLeading();
    return !trimmed.isEmpty() && "=+-@".indexOf(trimmed.charAt(0)) >= 0 ? "'" + value : value;
  }
}
