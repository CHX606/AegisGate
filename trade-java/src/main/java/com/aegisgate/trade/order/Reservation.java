package com.aegisgate.trade.order;

public record Reservation(long voucherId, long userId, long orderId) {
  public String member() {
    return voucherId + ":" + userId + ":" + orderId;
  }

  public static Reservation parse(String member) {
    String[] parts = member.split(":");
    if (parts.length != 3) throw new IllegalArgumentException("Invalid reservation member");
    return new Reservation(
        Long.parseLong(parts[0]), Long.parseLong(parts[1]), Long.parseLong(parts[2]));
  }
}
