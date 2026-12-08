package com.aegisgate.trade.batch;

import com.aegisgate.trade.http.JsonCodec;
import com.aegisgate.trade.messaging.OutboxMapper;
import java.util.UUID;
import org.apache.ibatis.session.ExecutorType;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class BatchShardWriter {
  private final SqlSessionTemplate batch;
  private final JsonCodec json;

  public BatchShardWriter(SqlSessionFactory sessions, JsonCodec json) {
    this.batch = new SqlSessionTemplate(sessions, ExecutorType.BATCH);
    this.json = json;
  }

  @Transactional
  public void write(String batchNo, int shardKey, int count) {
    BatchCodeMapper mapper = batch.getMapper(BatchCodeMapper.class);
    for (int index = 0; index < count; index++) {
      mapper.insert(batchNo, UUID.randomUUID().toString().replace("-", ""), shardKey);
    }
    batch
        .getMapper(OutboxMapper.class)
        .insert(
            "batch:" + batchNo + ":" + shardKey,
            "BATCH_MIRROR",
            json.write(new MirrorRequest(batchNo, shardKey)));
    batch.flushStatements();
  }

  public record MirrorRequest(String batchNo, int shardKey) {}
}
