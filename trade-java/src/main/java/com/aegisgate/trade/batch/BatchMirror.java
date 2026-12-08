package com.aegisgate.trade.batch;

import java.util.Map;
import java.util.stream.Collectors;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;

@Component
public class BatchMirror {
  private final BatchCodeMapper codes;
  private final RedissonClient redis;

  public BatchMirror(BatchCodeMapper codes, RedissonClient redis) {
    this.codes = codes;
    this.redis = redis;
  }

  public void mirror(BatchShardWriter.MirrorRequest request) {
    Map<String, String> values =
        codes.states(request.batchNo(), request.shardKey()).stream()
            .collect(
                Collectors.toMap(
                    BatchCodeMapper.CodeState::code, BatchCodeMapper.CodeState::status));
    if (values.isEmpty()) throw new IllegalStateException("Batch shard has no committed codes");
    String key = "ag:batch:" + request.batchNo() + ":" + request.shardKey();
    redis.<String, String>getMap(key, StringCodec.INSTANCE).putAll(values);
  }
}
