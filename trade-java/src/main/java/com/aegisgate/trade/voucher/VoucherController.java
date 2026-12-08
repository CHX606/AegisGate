package com.aegisgate.trade.voucher;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class VoucherController {
  private final VoucherCache cache;

  public VoucherController(VoucherCache cache) {
    this.cache = cache;
  }

  @GetMapping("/api/vouchers/{id}")
  public Voucher voucher(@PathVariable long id) {
    return cache.get(id);
  }
}
