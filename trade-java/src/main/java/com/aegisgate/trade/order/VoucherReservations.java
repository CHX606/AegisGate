package com.aegisgate.trade.order;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.redisson.api.RLock;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class VoucherReservations {
  private static final String PENDING = "ag:order:pending";
  private final RedissonClient redis;
  private final String reserve;
  private final String restore;

  public VoucherReservations(RedissonClient redis) throws IOException {
    this.redis = redis;
    reserve = script("seckill_voucher.lua");
    restore = script("restore_voucher.lua");
  }

  public RLock lock(long voucherId, long userId) {
    RLock lock = redis.getLock("ag:order:lock:" + voucherId + ":" + userId);
    try {
      if (!lock.tryLock(5, TimeUnit.SECONDS)) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Order is being processed");
      }
      return lock;
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while acquiring order lock", exception);
    }
  }

  public void reserve(Reservation reservation, int databaseStock) {
    redis
        .getBucket(stockKey(reservation.voucherId()), StringCodec.INSTANCE)
        .setIfAbsent(Integer.toString(databaseStock));
    Long result =
        redis
            .getScript(StringCodec.INSTANCE)
            .eval(
                RScript.Mode.READ_WRITE,
                reserve,
                RScript.ReturnType.INTEGER,
                keys(reservation),
                Long.toString(reservation.userId()),
                Long.toString(reservation.orderId()),
                Long.toString(System.currentTimeMillis()),
                reservation.member());
    if (result == -1) throw new ResponseStatusException(HttpStatus.CONFLICT, "One order per user");
    if (result == -2) throw new ResponseStatusException(HttpStatus.CONFLICT, "Voucher sold out");
  }

  public void committed(Reservation reservation) {
    redis.getScoredSortedSet(PENDING, StringCodec.INSTANCE).remove(reservation.member());
  }

  public void restore(Reservation reservation, boolean keepBuyer) {
    redis
        .getScript(StringCodec.INSTANCE)
        .eval(
            RScript.Mode.READ_WRITE,
            restore,
            RScript.ReturnType.INTEGER,
            keys(reservation),
            Long.toString(reservation.userId()),
            Long.toString(reservation.orderId()),
            reservation.member(),
            keepBuyer ? "1" : "0");
  }

  public Collection<String> stale() {
    return redis
        .<String>getScoredSortedSet(PENDING, StringCodec.INSTANCE)
        .valueRange(0, true, System.currentTimeMillis() - 60000, true, 0, 100);
  }

  private List<Object> keys(Reservation reservation) {
    String prefix = "ag:{voucher:" + reservation.voucherId() + "}:";
    return List.of(prefix + "stock", prefix + "buyers", prefix + "owners", PENDING);
  }

  private String stockKey(long voucherId) {
    return "ag:{voucher:" + voucherId + "}:stock";
  }

  private String script(String name) throws IOException {
    return new ClassPathResource("lua/" + name).getContentAsString(StandardCharsets.UTF_8);
  }
}
