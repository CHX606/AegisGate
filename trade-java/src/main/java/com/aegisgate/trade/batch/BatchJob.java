package com.aegisgate.trade.batch;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class BatchJob {
  private static final Logger LOG = LoggerFactory.getLogger(BatchJob.class);
  private static final int CHUNK_SIZE = 2000;
  private final ThreadPoolExecutor executor;
  private final BatchShardWriter writer;

  public BatchJob(ThreadPoolExecutor executor, BatchShardWriter writer) {
    this.executor = executor;
    this.writer = writer;
  }

  public BatchResult run(String batchNo, int count) {
    int shards = (count + CHUNK_SIZE - 1) / CHUNK_SIZE;
    CountDownLatch latch = new CountDownLatch(shards);
    AtomicInteger completed = new AtomicInteger();
    var failures = new ConcurrentLinkedQueue<RuntimeException>();
    for (int shard = 0; shard < shards; shard++) {
      int size = Math.min(CHUNK_SIZE, count - shard * CHUNK_SIZE);
      submit(batchNo, shard, size, new Progress(latch, completed, failures));
    }
    await(latch);
    if (!failures.isEmpty()) {
      failures.forEach(error -> LOG.error("Batch {} shard failed", batchNo, error));
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "Batch "
              + batchNo
              + " partially failed; "
              + completed.get()
              + " codes committed. Committed shards are not rolled back.");
    }
    return new BatchResult(batchNo, completed.get(), shards, "pending");
  }

  private void submit(String batchNo, int shard, int count, Progress progress) {
    try {
      executor.execute(() -> write(batchNo, shard, count, progress));
    } catch (RuntimeException exception) {
      progress.failures().add(exception);
      progress.latch().countDown();
    }
  }

  private void write(String batchNo, int shard, int count, Progress progress) {
    try {
      writer.write(batchNo, shard, count);
      progress.completed().addAndGet(count);
    } catch (RuntimeException exception) {
      progress.failures().add(exception);
    } finally {
      progress.latch().countDown();
    }
  }

  private void await(CountDownLatch latch) {
    boolean interrupted = false;
    while (latch.getCount() > 0) {
      try {
        latch.await();
      } catch (InterruptedException exception) {
        interrupted = true;
      }
    }
    if (interrupted) {
      Thread.currentThread().interrupt();
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "Batch wait interrupted; submitted shards completed and may have committed");
    }
  }

  public record BatchResult(String batchNo, int count, int shards, String redisMirror) {}

  private record Progress(
      CountDownLatch latch,
      AtomicInteger completed,
      ConcurrentLinkedQueue<RuntimeException> failures) {}
}
