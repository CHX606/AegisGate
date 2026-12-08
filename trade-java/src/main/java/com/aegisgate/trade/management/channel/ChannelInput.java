package com.aegisgate.trade.management.channel;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChannelInput(
    @NotBlank @Size(max = 64) String name,
    @NotBlank @Size(max = 255) String baseUrl,
    @Size(max = 4096) String apiKey,
    boolean clearApiKey,
    @Min(1) @Max(100) int weight,
    boolean enabled) {}
