package com.aegisgate.trade.management.analytics;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.math.BigDecimal;

public record UsageSummary(
    long requests,
    long promptTokens,
    long completionTokens,
    long totalTokens,
    @JsonSerialize(using = ToStringSerializer.class) BigDecimal totalCost,
    double successRate,
    double avgLatencyMs,
    double avgTtftMs) {}
