package com.aegisgate.trade.account;

import com.aegisgate.trade.messaging.OutboxWriter;
import org.redisson.api.RedissonClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class QuotaService {
  private final TenantMapper tenants;
  private final OutboxWriter outbox;
  private final RedissonClient redis;

  public QuotaService(TenantMapper tenants, OutboxWriter outbox, RedissonClient redis) {
    this.tenants = tenants;
    this.outbox = outbox;
    this.redis = redis;
  }

  @Transactional
  public TenantAccount update(long id, int qps) {
    if (tenants.quota(id, qps) != 1) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Tenant not found");
    }
    TenantAccount account = tenants.find(id);
    outbox.append(
        "quota:" + id + ":" + account.version(),
        "TENANT_INVALIDATE",
        new Invalidation(account.apiKeyHash()));
    return account;
  }

  public void invalidate(String hash) {
    redis.getBucket("ag:tenant:" + hash).delete();
  }

  public record Invalidation(String hash) {}
}
