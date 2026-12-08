package com.aegisgate.trade.management.model;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.math.BigDecimal;
import java.util.List;

public record ModelView(
    @JsonSerialize(using = ToStringSerializer.class) long id,
    String alias,
    String displayName,
    @JsonSerialize(using = ToStringSerializer.class) BigDecimal inputPrice,
    @JsonSerialize(using = ToStringSerializer.class) BigDecimal outputPrice,
    boolean enabled,
    List<ModelRoute> routes) {
  public static ModelView of(ModelRow row, List<ModelRoute> routes) {
    return new ModelView(
        row.id(),
        row.alias(),
        row.displayName(),
        row.inputPrice(),
        row.outputPrice(),
        row.enabled(),
        routes);
  }
}
