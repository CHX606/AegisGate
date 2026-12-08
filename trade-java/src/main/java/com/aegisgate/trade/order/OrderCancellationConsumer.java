package com.aegisgate.trade.order;

import com.aegisgate.trade.http.JsonCodec;
import java.nio.charset.StandardCharsets;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class OrderCancellationConsumer {
  private final JsonCodec json;
  private final OrderTransactions transactions;

  public OrderCancellationConsumer(JsonCodec json, OrderTransactions transactions) {
    this.json = json;
    this.transactions = transactions;
  }

  @RabbitListener(queues = "order.cancel.queue")
  public void consume(Message message) {
    var order =
        json.read(
            new String(message.getBody(), StandardCharsets.UTF_8),
            OrderTransactions.OrderMessage.class);
    if (order.orderId() <= 0) throw new IllegalArgumentException("Invalid order ID");
    transactions.close(order.orderId());
  }
}
