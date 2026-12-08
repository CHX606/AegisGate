package com.aegisgate.trade.billing;

import com.aegisgate.trade.account.TenantAccount;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/billing")
public class BillingController {
  private final BillingMapper billing;

  public BillingController(BillingMapper billing) {
    this.billing = billing;
  }

  @GetMapping
  public Page cursor(
      @RequestAttribute TenantAccount tenant,
      @RequestParam(defaultValue = "9223372036854775807") @Min(1) long cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
    List<BillingRow> rows = billing.seek(tenant.id(), cursor, limit + 1);
    boolean hasMore = rows.size() > limit;
    List<BillingRow> items = hasMore ? rows.subList(0, limit) : rows;
    String next = hasMore ? Long.toString(items.getLast().id()) : null;
    return new Page(items, next);
  }

  @GetMapping("/offset")
  public Page offset(
      @RequestAttribute TenantAccount tenant,
      @RequestParam(defaultValue = "0") @Min(0) @Max(10000000) int offset,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
    return new Page(billing.offset(tenant.id(), offset, limit), null);
  }

  public record Page(List<BillingRow> items, String nextCursor) {}
}
