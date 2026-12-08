package com.aegisgate.trade.voucher;

import com.aegisgate.trade.http.JsonCodec;
import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class VoucherCache {
  private final RedissonClient redis;
  private final VoucherMapper vouchers;
  private final JsonCodec json;

  public VoucherCache(RedissonClient redis, VoucherMapper vouchers, JsonCodec json) {
    this.redis = redis;
    this.vouchers = vouchers;
    this.json = json;
  }

  public Voucher get(long id) {
    RBucket<String> bucket = redis.getBucket(key(id), StringCodec.INSTANCE);
    String cached = bucket.get();
    if (cached != null) return decode(cached);
    RLock lock = redis.getLock("lock:pkg:" + id);
    acquire(lock);
    try {
      cached = bucket.get();
      if (cached != null) return decode(cached);
      return rebuild(bucket, id);
    } finally {
      lock.unlock();
    }
  }

  public void invalidate(long id) {
    redis.getBucket(key(id)).delete();
  }

  private Voucher rebuild(RBucket<String> bucket, long id) {
    Voucher voucher = vouchers.find(id);
    if (voucher == null) {
      bucket.set("NULL", Duration.ofSeconds(60));
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Voucher not found");
    }
    int ttl = 300 + ThreadLocalRandom.current().nextInt(300);
    bucket.set(json.write(voucher), Duration.ofSeconds(ttl));
    return voucher;
  }

  private Voucher decode(String value) {
    if ("NULL".equals(value)) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Voucher not found");
    }
    return json.read(value, Voucher.class);
  }

  private void acquire(RLock lock) {
    try {
      if (!lock.tryLock(5, TimeUnit.SECONDS)) {
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Voucher cache busy");
      }
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while rebuilding voucher cache", exception);
    }
  }

  private String key(long id) {
    return "ag:voucher:" + id;
  }
}
