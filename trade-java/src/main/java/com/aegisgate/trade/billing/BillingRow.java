package com.aegisgate.trade.billing;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.math.BigDecimal;

public record BillingRow(
    @JsonSerialize(using = ToStringSerializer.class) long id,
    @JsonSerialize(using = ToStringSerializer.class) long tenantId,
    long consumeTokens,
    String modelName,
    BigDecimal costAmount) {}
