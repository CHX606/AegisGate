package com.aegisgate.trade.management.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public record ModelInput(
    @NotBlank @Size(max = 128) String alias,
    @NotBlank @Size(max = 128) String displayName,
    @NotNull @DecimalMin("0") @DecimalMax("100000") @Digits(integer = 6, fraction = 6)
        BigDecimal inputPrice,
    @NotNull @DecimalMin("0") @DecimalMax("100000") @Digits(integer = 6, fraction = 6)
        BigDecimal outputPrice,
    boolean enabled,
    @NotEmpty @Size(max = 16) List<@Valid ModelRoute> routes) {}
