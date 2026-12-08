package com.aegisgate.trade.config;

import org.redisson.api.RedissonClient;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

@Component("redis")
public class RedisHealth implements HealthIndicator {
  private final RedissonClient redis;

  public RedisHealth(RedissonClient redis) {
    this.redis = redis;
  }

  @Override
  public Health health() {
    try {
      redis.getBucket("ag:health:readiness").isExists();
      return Health.up().build();
    } catch (RuntimeException exception) {
      return Health.down(exception).build();
    }
  }
}
