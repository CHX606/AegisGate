package com.aegisgate.trade.billing;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.math.RoundingMode;

public record BillingUsage(
    @NotBlank @Size(max = 64) String requestId,
    @NotNull @Min(1) Long tenantId,
    @NotBlank @Size(max = 128) String modelName,
    @NotNull @Min(0) Long promptTokens,
    @NotNull @Min(0) Long completionTokens,
    @NotNull @Min(0) Long consumeTokens,
    @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 6) BigDecimal costAmount,
    @NotBlank @Size(max = 64) String upstreamNode,
    boolean fallbackTriggered,
    @NotBlank @Size(max = 128) String upstreamModel,
    @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 6) BigDecimal inputPrice,
    @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 6) BigDecimal outputPrice,
    @NotNull @Pattern(regexp = "USD") String currency,
    @NotNull @Pattern(regexp = "SUCCESS|FAILED|CANCELLED|INCOMPLETE|RECOVERED") String status,
    @Min(0) @Max(599) int httpStatus,
    @Min(0) long latencyMs,
    @Min(0) long ttftMs,
    @NotNull @Size(max = 64) String errorCode) {
  public BillingUsage {
    costAmount = normalize(costAmount);
    inputPrice = normalize(inputPrice);
    outputPrice = normalize(outputPrice);
  }

  private static BigDecimal normalize(BigDecimal amount) {
    return amount == null ? null : amount.setScale(6, RoundingMode.UNNECESSARY);
  }
}
