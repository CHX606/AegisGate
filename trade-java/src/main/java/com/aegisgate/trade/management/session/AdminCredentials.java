package com.aegisgate.trade.management.session;

import com.fasterxml.jackson.annotation.JsonProperty;

public record AdminCredentials(
    String username, @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password) {
  public String normalizedUsername() {
    String value = username == null ? "" : username.strip();
    if (!value.matches("[A-Za-z0-9_.-]{3,32}")) {
      throw new IllegalArgumentException("Username requires 3–32 ASCII letters, digits, _, . or -");
    }
    return value;
  }

  public String loginName() {
    try {
      return normalizedUsername();
    } catch (IllegalArgumentException exception) {
      return "<invalid>";
    }
  }

  @Override
  public String toString() {
    return "AdminCredentials[redacted]";
  }
}
