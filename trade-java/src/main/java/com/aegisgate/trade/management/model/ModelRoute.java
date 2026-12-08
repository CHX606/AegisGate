package com.aegisgate.trade.management.model;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ModelRoute(
    @Min(1) @JsonSerialize(using = ToStringSerializer.class) long channelId,
    @NotBlank @Size(max = 128) String upstreamModel) {}
