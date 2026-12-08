package com.aegisgate.trade.order;

import org.redisson.api.RLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OrderRecovery {
  private static final Logger LOG = LoggerFactory.getLogger(OrderRecovery.class);
  private final VoucherReservations reservations;
  private final OrderMapper orders;
  private final OrderTransactions transactions;
  private final long ttlMs;

  public OrderRecovery(
      VoucherReservations reservations,
      OrderMapper orders,
      OrderTransactions transactions,
      @Value("${aegisgate.order-ttl-ms}") long ttlMs) {
    this.reservations = reservations;
    this.orders = orders;
    this.transactions = transactions;
    this.ttlMs = ttlMs;
  }

  @Scheduled(fixedDelay = 10000, initialDelay = 10000)
  public void recoverReservations() {
    for (String member : reservations.stale()) {
      try {
        recover(Reservation.parse(member));
      } catch (RuntimeException exception) {
        LOG.error("Reservation reconciliation failed for {}", member, exception);
      }
    }
  }

  @Scheduled(fixedDelay = 30000, initialDelay = 30000)
  public void closeExpired() {
    for (VoucherOrder order : orders.expired(ttlMs)) {
      try {
        transactions.close(order.orderId());
      } catch (RuntimeException exception) {
        LOG.error("Expired order recovery failed for {}", order.orderId(), exception);
      }
    }
  }

  private void recover(Reservation reservation) {
    RLock lock = reservations.lock(reservation.voucherId(), reservation.userId());
    try {
      VoucherOrder order = orders.find(reservation.orderId());
      if (order == null) reservations.restore(reservation, false);
      else reservations.committed(reservation);
    } finally {
      lock.unlock();
    }
  }
}
