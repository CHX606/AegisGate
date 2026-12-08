package com.aegisgate.trade.management.analytics;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.math.BigDecimal;

public record UsageGroup(
    String name,
    long requests,
    long totalTokens,
    @JsonSerialize(using = ToStringSerializer.class) BigDecimal totalCost) {}
