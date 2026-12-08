package com.aegisgate.trade.account;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccountController {
  private final QuotaService quota;

  public AccountController(QuotaService quota) {
    this.quota = quota;
  }

  @GetMapping("/api/account")
  public TenantAccount account(@RequestAttribute TenantAccount tenant) {
    return tenant;
  }

  @PutMapping("/api/admin/tenants/{id}/quota")
  public TenantAccount quota(@PathVariable long id, @Valid @RequestBody QuotaRequest request) {
    TenantAccount result = quota.update(id, request.qpsLimit());
    quota.invalidate(result.apiKeyHash());
    return result;
  }

  public record QuotaRequest(@Min(1) @Max(100000) int qpsLimit) {}
}
