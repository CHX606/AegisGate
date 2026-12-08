package com.aegisgate.trade.order;

import cn.hutool.core.lang.Snowflake;
import com.aegisgate.trade.voucher.Voucher;
import com.aegisgate.trade.voucher.VoucherMapper;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.redisson.api.RLock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrderService {
  private final OrderMapper orders;
  private final VoucherMapper vouchers;
  private final VoucherReservations reservations;
  private final OrderTransactions transactions;
  private final Snowflake ids;

  public OrderService(
      OrderMapper orders,
      VoucherMapper vouchers,
      VoucherReservations reservations,
      OrderTransactions transactions,
      Snowflake ids) {
    this.orders = orders;
    this.vouchers = vouchers;
    this.reservations = reservations;
    this.transactions = transactions;
    this.ids = ids;
  }

  public VoucherOrder create(long voucherId, long userId) {
    RLock lock = reservations.lock(voucherId, userId);
    try {
      VoucherOrder existing = orders.existing(userId, voucherId);
      if (existing != null) return existing;
      Voucher voucher = active(voucherId);
      Reservation reservation = new Reservation(voucherId, userId, ids.nextId());
      reservations.reserve(reservation, voucher.stock());
      return persist(reservation);
    } finally {
      lock.unlock();
    }
  }

  private VoucherOrder persist(Reservation reservation) {
    try {
      VoucherOrder order = transactions.create(reservation);
      reservations.committed(reservation);
      return order;
    } catch (RuntimeException failure) {
      compensate(reservation, failure);
      throw failure;
    }
  }

  private void compensate(Reservation reservation, RuntimeException original) {
    try {
      if (orders.find(reservation.orderId()) == null) reservations.restore(reservation, false);
    } catch (RuntimeException compensationFailure) {
      original.addSuppressed(compensationFailure);
      // Pending reservation remains durable and the reconciler retries it.
    }
  }

  private Voucher active(long id) {
    Voucher voucher = vouchers.find(id);
    if (voucher == null)
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Voucher not found");
    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
    if (now.isBefore(voucher.startTime()) || !now.isBefore(voucher.endTime())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Voucher activity is inactive");
    }
    return voucher;
  }
}
