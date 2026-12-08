package com.aegisgate.trade.management.system;

import com.aegisgate.trade.order.OrderMapper;
import com.aegisgate.trade.order.VoucherOrder;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
@RequestMapping("/api/admin/orders")
public class OrderAdminController {
  private final OrderMapper orders;

  public OrderAdminController(OrderMapper orders) {
    this.orders = orders;
  }

  @GetMapping
  public List<VoucherOrder> list(@RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
    return orders.latest(limit);
  }
}
