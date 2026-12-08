package com.aegisgate.trade.messaging;

import com.aegisgate.trade.http.JsonCodec;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OutboxWriter {
  private final OutboxMapper mapper;
  private final JsonCodec json;

  public OutboxWriter(OutboxMapper mapper, JsonCodec json) {
    this.mapper = mapper;
    this.json = json;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void append(String key, String type, Object payload) {
    mapper.insert(key, type, json.write(payload));
  }
}
