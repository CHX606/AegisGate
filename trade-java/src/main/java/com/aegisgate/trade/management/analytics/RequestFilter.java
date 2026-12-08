package com.aegisgate.trade.management.analytics;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Set;

public record RequestFilter(LocalDateTime from, String model, String status, Long tenantId) {
  private static final Set<String> STATES =
      Set.of("SUCCESS", "FAILED", "CANCELLED", "INCOMPLETE", "RECOVERED");

  public static RequestFilter of(int days, String model, String status, Long tenantId) {
    if (days < 1 || days > 90 || (tenantId != null && tenantId < 1)) {
      throw new IllegalArgumentException("Invalid log range");
    }
    String selected = blankToNull(status);
    if (selected != null && !STATES.contains(selected))
      throw new IllegalArgumentException("Invalid status");
    if (model != null && model.length() > 128) throw new IllegalArgumentException("Invalid model");
    return new RequestFilter(
        LocalDate.now(ZoneOffset.UTC).minusDays(days - 1).atStartOfDay(),
        blankToNull(model),
        selected,
        tenantId);
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }
}
