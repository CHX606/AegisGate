package com.aegisgate.trade.account;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

public record TenantAccount(
    @JsonSerialize(using = ToStringSerializer.class) long id,
    @JsonIgnore String apiKeyHash,
    long tokenBalance,
    long frozenBalance,
    int qpsLimit,
    int version,
    String name,
    boolean enabled) {}
