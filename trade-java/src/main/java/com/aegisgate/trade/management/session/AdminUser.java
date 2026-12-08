package com.aegisgate.trade.management.session;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.LocalDateTime;

public record AdminUser(
    int id, String username, @JsonIgnore String passwordHash, LocalDateTime createdAt) {
  @Override
  public String toString() {
    return "AdminUser[id=" + id + "]";
  }
}
