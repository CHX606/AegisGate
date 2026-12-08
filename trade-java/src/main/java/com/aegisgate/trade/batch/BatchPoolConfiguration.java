package com.aegisgate.trade.batch;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.CustomizableThreadFactory;

@Configuration
public class BatchPoolConfiguration {
  @Bean(destroyMethod = "shutdown")
  ThreadPoolExecutor voucherBatchExecutor() {
    return new ThreadPoolExecutor(
        8,
        16,
        60,
        TimeUnit.SECONDS,
        new LinkedBlockingQueue<>(2000),
        new CustomizableThreadFactory("voucher-batch-"),
        new ShutdownAwareCallerRunsPolicy());
  }

  private static class ShutdownAwareCallerRunsPolicy extends ThreadPoolExecutor.CallerRunsPolicy {
    @Override
    public void rejectedExecution(Runnable task, ThreadPoolExecutor executor) {
      if (executor.isShutdown())
        throw new RejectedExecutionException("Batch pool is shutting down");
      super.rejectedExecution(task, executor);
    }
  }
}
