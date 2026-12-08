package com.aegisgate.trade.management.analytics;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.math.BigDecimal;
import java.time.LocalDate;

public record DailyUsage(
    LocalDate date,
    long requests,
    long totalTokens,
    @JsonSerialize(using = ToStringSerializer.class) BigDecimal totalCost) {}
