package com.aegisgate.trade.voucher;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import java.time.LocalDateTime;

public record Voucher(
    @JsonSerialize(using = ToStringSerializer.class) long id,
    String title,
    int stock,
    LocalDateTime startTime,
    LocalDateTime endTime,
    int version) {}
