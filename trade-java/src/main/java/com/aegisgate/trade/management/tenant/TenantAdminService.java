package com.aegisgate.trade.management.tenant;

import cn.hutool.core.lang.Snowflake;
import com.aegisgate.trade.account.QuotaService;
import com.aegisgate.trade.account.TenantAccount;
import com.aegisgate.trade.account.TenantMapper;
import com.aegisgate.trade.messaging.OutboxWriter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TenantAdminService {
  private final TenantAdminMapper admin;
  private final TenantMapper tenants;
  private final Snowflake ids;
  private final ApiKeys keys;
  private final OutboxWriter outbox;

  public TenantAdminService(
      TenantAdminMapper admin,
      TenantMapper tenants,
      Snowflake ids,
      ApiKeys keys,
      OutboxWriter outbox) {
    this.admin = admin;
    this.tenants = tenants;
    this.ids = ids;
    this.keys = keys;
    this.outbox = outbox;
  }

  @Transactional
  public Created create(TenantInputs.Create body) {
    long id = ids.nextId();
    String key = keys.generate();
    admin.create(id, ApiKeys.hash(key), body);
    return new Created(require(id), key);
  }

  @Transactional
  public TenantAccount update(long id, TenantInputs.Update body) {
    require(id);
    admin.update(id, body);
    TenantAccount account = require(id);
    invalidate(account, account.apiKeyHash(), "update");
    return account;
  }

  @Transactional
  public Rotated rotate(long id) {
    TenantAccount previous = require(id);
    String key = keys.generate();
    String hash = ApiKeys.hash(key);
    admin.rotate(id, hash);
    TenantAccount current = require(id);
    invalidate(current, previous.apiKeyHash(), "old");
    invalidate(current, hash, "new");
    return new Rotated(key);
  }

  private TenantAccount require(long id) {
    TenantAccount tenant = tenants.find(id);
    if (tenant == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Tenant not found");
    return tenant;
  }

  private void invalidate(TenantAccount tenant, String hash, String suffix) {
    outbox.append(
        "tenant:" + tenant.id() + ":" + tenant.version() + ":" + suffix,
        "TENANT_INVALIDATE",
        new QuotaService.Invalidation(hash));
  }

  public record Created(TenantAccount tenant, String apiKey) {}

  public record Rotated(String apiKey) {}
}
