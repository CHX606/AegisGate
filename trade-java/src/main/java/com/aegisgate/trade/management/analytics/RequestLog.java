package com.aegisgate.trade.management.analytics;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RequestLog(
    @JsonSerialize(using = ToStringSerializer.class) long id,
    String requestId,
    @JsonSerialize(using = ToStringSerializer.class) long tenantId,
    String modelName,
    String upstreamModel,
    String upstreamNode,
    long promptTokens,
    long completionTokens,
    long consumeTokens,
    @JsonSerialize(using = ToStringSerializer.class) BigDecimal costAmount,
    String currency,
    String status,
    int httpStatus,
    long latencyMs,
    long ttftMs,
    boolean fallbackTriggered,
    String errorCode,
    LocalDateTime createdAt) {}
