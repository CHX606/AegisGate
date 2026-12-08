package com.aegisgate.trade.batch;

import java.util.concurrent.TimeUnit;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BatchService {
  private final RedissonClient redis;
  private final BatchCodeMapper codes;
  private final BatchJob job;

  public BatchService(RedissonClient redis, BatchCodeMapper codes, BatchJob job) {
    this.redis = redis;
    this.codes = codes;
    this.job = job;
  }

  public BatchJob.BatchResult generate(String batchNo, int count) {
    RLock lock = redis.getLock("ag:batch:lock:" + batchNo);
    acquire(lock);
    try {
      if (codes.count(batchNo) > 0) {
        throw new ResponseStatusException(
            HttpStatus.CONFLICT,
            "Batch already exists, possibly partially committed; use a new batchNo");
      }
      return job.run(batchNo, count);
    } finally {
      lock.unlock();
    }
  }

  private void acquire(RLock lock) {
    try {
      if (!lock.tryLock(0, TimeUnit.SECONDS)) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Batch is already running");
      }
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while acquiring batch lock", exception);
    }
  }
}
