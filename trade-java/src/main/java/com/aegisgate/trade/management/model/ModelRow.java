package com.aegisgate.trade.management.model;

import java.math.BigDecimal;

public record ModelRow(
    long id,
    String alias,
    String displayName,
    BigDecimal inputPrice,
    BigDecimal outputPrice,
    boolean enabled) {}
