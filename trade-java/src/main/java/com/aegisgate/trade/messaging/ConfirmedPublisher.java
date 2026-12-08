package com.aegisgate.trade.messaging;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
public class ConfirmedPublisher {
  private final RabbitTemplate rabbit;

  public ConfirmedPublisher(RabbitTemplate rabbit) {
    this.rabbit = rabbit;
  }

  public void delay(OutboxEvent event) throws Exception {
    MessageProperties properties = new MessageProperties();
    properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
    properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
    properties.setMessageId(event.eventKey());
    Message message = new Message(event.payload().getBytes(StandardCharsets.UTF_8), properties);
    CorrelationData correlation = new CorrelationData(event.eventKey());
    rabbit.send("order.delay.exchange", "order.delay", message, correlation);
    var confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
    if (!confirm.isAck() || correlation.getReturned() != null) {
      throw new IllegalStateException("Order delay event was not routed and confirmed");
    }
  }
}
