package com.aegisgate.trade.management.analytics;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
@RequestMapping("/api/admin/overview")
public class OverviewController {
  private final StatisticsMapper statistics;

  public OverviewController(StatisticsMapper statistics) {
    this.statistics = statistics;
  }

  @GetMapping
  public Overview get(@RequestParam(defaultValue = "7") @Min(1) @Max(90) int days) {
    LocalDate from = LocalDate.now(ZoneOffset.UTC).minusDays(days - 1);
    return new Overview(
        statistics.summary(from.atStartOfDay()),
        daily(from, days),
        statistics.models(from.atStartOfDay()),
        statistics.channels(from.atStartOfDay()));
  }

  private List<DailyUsage> daily(LocalDate from, int days) {
    var byDay = new HashMap<LocalDate, DailyUsage>();
    for (DailyUsage day : statistics.daily(from.atStartOfDay())) byDay.put(day.date(), day);
    var result = new ArrayList<DailyUsage>();
    for (int index = 0; index < days; index++) {
      LocalDate date = from.plusDays(index);
      result.add(byDay.getOrDefault(date, new DailyUsage(date, 0, 0, BigDecimal.ZERO)));
    }
    return result;
  }

  public record Overview(
      UsageSummary summary,
      List<DailyUsage> daily,
      List<UsageGroup> byModel,
      List<UsageGroup> byChannel) {}
}
