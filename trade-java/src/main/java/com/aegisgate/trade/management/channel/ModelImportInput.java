package com.aegisgate.trade.management.channel;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record ModelImportInput(
    @NotEmpty @Size(max = 200) List<@NotBlank String> modelIds,
    @NotNull BigDecimal inputPrice,
    @NotNull BigDecimal outputPrice) {}
