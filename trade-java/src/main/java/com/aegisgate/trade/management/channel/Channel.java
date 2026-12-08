package com.aegisgate.trade.management.channel;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.time.LocalDateTime;

public record Channel(
    @JsonSerialize(using = ToStringSerializer.class) long id,
    String name,
    String baseUrl,
    @JsonIgnore String apiKeyCiphertext,
    int weight,
    boolean enabled,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {
  public boolean hasApiKey() {
    return apiKeyCiphertext != null && !apiKeyCiphertext.isBlank();
  }

  @com.fasterxml.jackson.annotation.JsonProperty("hasApiKey")
  public boolean keyConfigured() {
    return hasApiKey();
  }
}
