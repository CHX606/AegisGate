package com.aegisgate.trade.management.analytics;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
@RequestMapping("/api/admin/requests")
public class RequestLogController {
  private final RequestLogMapper logs;

  public RequestLogController(RequestLogMapper logs) {
    this.logs = logs;
  }

  @GetMapping
  public Page list(
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit,
      @RequestParam(defaultValue = "9223372036854775807") @Min(1) long cursor,
      @RequestParam(defaultValue = "7") int days,
      @RequestParam(required = false) String model,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) Long tenantId) {
    List<RequestLog> rows =
        logs.list(RequestFilter.of(days, model, status, tenantId), cursor, limit + 1);
    boolean hasMore = rows.size() > limit;
    List<RequestLog> items = hasMore ? rows.subList(0, limit) : rows;
    return new Page(items, hasMore ? Long.toString(items.getLast().id()) : null);
  }

  public record Page(List<RequestLog> items, String nextCursor) {}
}
