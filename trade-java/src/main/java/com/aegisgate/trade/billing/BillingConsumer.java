package com.aegisgate.trade.billing;

import com.aegisgate.trade.http.JsonCodec;
import java.nio.charset.StandardCharsets;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class BillingConsumer {
  private final JsonCodec json;
  private final BillingService service;

  public BillingConsumer(JsonCodec json, BillingService service) {
    this.json = json;
    this.service = service;
  }

  @RabbitListener(queues = "billing.usage.queue")
  public void consume(Message message) {
    String body = new String(message.getBody(), StandardCharsets.UTF_8);
    service.record(json.read(body, BillingUsage.class));
  }
}
