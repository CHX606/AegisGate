package com.aegisgate.trade.batch;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BatchController {
  private final BatchService batches;

  public BatchController(BatchService batches) {
    this.batches = batches;
  }

  @PostMapping("/api/admin/voucher-batches")
  public BatchJob.BatchResult create(@Valid @RequestBody BatchRequest request) {
    return batches.generate(request.batchNo(), request.count());
  }

  public record BatchRequest(
      @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9_-]+") String batchNo,
      @Min(1) @Max(1000000) int count) {}
}
