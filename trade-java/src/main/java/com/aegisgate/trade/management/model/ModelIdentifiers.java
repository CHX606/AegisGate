package com.aegisgate.trade.management.model;

import java.nio.charset.StandardCharsets;

public final class ModelIdentifiers {
  private ModelIdentifiers() {}

  public static String requireValid(String value) {
    if (value == null
        || value.isBlank()
        || !StandardCharsets.UTF_8.newEncoder().canEncode(value)
        || value.getBytes(StandardCharsets.UTF_8).length > 128
        || value.codePoints().anyMatch(Character::isISOControl)) {
      throw new IllegalArgumentException(
          "Model IDs require 1–128 UTF-8 bytes without control characters");
    }
    return value;
  }
}
