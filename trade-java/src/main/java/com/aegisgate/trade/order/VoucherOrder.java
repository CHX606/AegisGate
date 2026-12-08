package com.aegisgate.trade.order;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.time.LocalDateTime;

public record VoucherOrder(
    @JsonSerialize(using = ToStringSerializer.class) long orderId,
    @JsonSerialize(using = ToStringSerializer.class) long userId,
    @JsonSerialize(using = ToStringSerializer.class) long voucherId,
    String status,
    int version,
    LocalDateTime createdAt) {
  public Reservation reservation() {
    return new Reservation(voucherId, userId, orderId);
  }
}
