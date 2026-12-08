package com.aegisgate.trade.order;

import com.aegisgate.trade.messaging.OutboxWriter;
import com.aegisgate.trade.voucher.VoucherMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrderTransactions {
  private final OrderMapper orders;
  private final VoucherMapper vouchers;
  private final OutboxWriter outbox;
  private final long ttlMs;

  public OrderTransactions(
      OrderMapper orders,
      VoucherMapper vouchers,
      OutboxWriter outbox,
      @Value("${aegisgate.order-ttl-ms}") long ttlMs) {
    this.orders = orders;
    this.vouchers = vouchers;
    this.outbox = outbox;
    this.ttlMs = ttlMs;
  }

  @Transactional
  public VoucherOrder create(Reservation reservation) {
    if (vouchers.deduct(reservation.voucherId()) != 1) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Voucher unavailable");
    }
    orders.insert(reservation);
    outbox.append(
        "delay:" + reservation.orderId(), "ORDER_DELAY", new OrderMessage(reservation.orderId()));
    invalidate(reservation.orderId(), reservation.voucherId(), "created");
    return orders.find(reservation.orderId());
  }

  @Transactional
  public VoucherOrder pay(long id, long userId) {
    VoucherOrder order = owned(id, userId);
    if ("PAID".equals(order.status())) return order;
    if (orders.pay(id, userId, order.version(), ttlMs) != 1) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Order is closed or expired");
    }
    return orders.find(id);
  }

  @Transactional
  public void close(long id) {
    VoucherOrder order = orders.find(id);
    if (order == null || !"UNPAID".equals(order.status())) return;
    if (orders.close(id, order.version(), ttlMs) != 1) return;
    if (vouchers.restore(order.voucherId()) != 1) {
      throw new IllegalStateException("Order voucher disappeared");
    }
    outbox.append("refund:" + id, "ORDER_REFUND", order.reservation());
    invalidate(id, order.voucherId(), "closed");
  }

  public VoucherOrder owned(long id, long userId) {
    VoucherOrder order = orders.find(id);
    if (order == null || order.userId() != userId) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
    }
    return order;
  }

  private void invalidate(long orderId, long voucherId, String state) {
    outbox.append(
        "voucher-cache:" + orderId + ":" + state,
        "VOUCHER_INVALIDATE",
        new VoucherInvalidation(voucherId));
  }

  public record OrderMessage(long orderId) {}

  public record VoucherInvalidation(long voucherId) {}
}
