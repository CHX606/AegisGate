package com.aegisgate.trade.order;

import com.aegisgate.trade.account.TenantAccount;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderController {
  private final OrderService service;
  private final OrderTransactions transactions;

  public OrderController(OrderService service, OrderTransactions transactions) {
    this.service = service;
    this.transactions = transactions;
  }

  @PostMapping("/api/vouchers/{id}/orders")
  @ResponseStatus(HttpStatus.CREATED)
  public VoucherOrder create(@PathVariable long id, @RequestAttribute TenantAccount tenant) {
    return service.create(id, tenant.id());
  }

  @GetMapping("/api/orders/{orderId}")
  public VoucherOrder get(@PathVariable long orderId, @RequestAttribute TenantAccount tenant) {
    return transactions.owned(orderId, tenant.id());
  }

  @PostMapping("/api/orders/{orderId}/pay")
  public VoucherOrder pay(@PathVariable long orderId, @RequestAttribute TenantAccount tenant) {
    return transactions.pay(orderId, tenant.id());
  }
}
