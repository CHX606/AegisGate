package com.aegisgate.trade.management.tenant;

import jakarta.validation.constraints.*;

public final class TenantInputs {
  private TenantInputs() {}

  public record Create(
      @NotBlank @Size(max = 128) String name,
      @Min(0) @Max(1_000_000_000_000L) long tokenBalance,
      @Min(1) @Max(100000) int qpsLimit) {}

  public record Update(
      @NotBlank @Size(max = 128) String name, boolean enabled, @Min(1) @Max(100000) int qpsLimit) {}
}
