package com.aegisgate.trade.management.tenant;

import com.aegisgate.trade.account.TenantAccount;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/tenants")
public class TenantAdminController {
  private final TenantAdminMapper tenants;
  private final TenantAdminService service;

  public TenantAdminController(TenantAdminMapper tenants, TenantAdminService service) {
    this.tenants = tenants;
    this.service = service;
  }

  @GetMapping
  public List<TenantAccount> list() {
    return tenants.all();
  }

  @PostMapping
  public TenantAdminService.Created create(@Valid @RequestBody TenantInputs.Create body) {
    return service.create(body);
  }

  @PutMapping("/{id}")
  public TenantAccount update(@PathVariable long id, @Valid @RequestBody TenantInputs.Update body) {
    return service.update(id, body);
  }

  @PostMapping("/{id}/rotate-key")
  public TenantAdminService.Rotated rotate(@PathVariable long id) {
    return service.rotate(id);
  }
}
