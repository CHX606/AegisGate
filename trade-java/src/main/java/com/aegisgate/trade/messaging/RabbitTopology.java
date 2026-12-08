package com.aegisgate.trade.messaging;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitTopology {
  @Bean
  Declarables billingTopology() {
    DirectExchange exchange = new DirectExchange("billing.exchange");
    DirectExchange dlx = new DirectExchange("billing.dlx.exchange");
    Queue usage =
        QueueBuilder.durable("billing.usage.queue")
            .deadLetterExchange(dlx.getName())
            .deadLetterRoutingKey("billing.dead")
            .build();
    Queue dead = QueueBuilder.durable("billing.dead.queue").build();
    return new Declarables(
        exchange,
        dlx,
        usage,
        dead,
        BindingBuilder.bind(usage).to(exchange).with("billing.usage"),
        BindingBuilder.bind(dead).to(dlx).with("billing.dead"));
  }

  @Bean
  Declarables orderTopology(@Value("${aegisgate.order-ttl-ms}") int ttl) {
    if (ttl < 1000) throw new IllegalArgumentException("ORDER_TTL_MS must be >= 1000");
    DirectExchange delayExchange = new DirectExchange("order.delay.exchange");
    DirectExchange dlx = new DirectExchange("order.dlx.exchange");
    DirectExchange failure = new DirectExchange("order.failure.exchange");
    Queue delay =
        QueueBuilder.durable("order.delay.queue")
            .ttl(ttl)
            .deadLetterExchange(dlx.getName())
            .deadLetterRoutingKey("order.cancel")
            .build();
    Queue cancel =
        QueueBuilder.durable("order.cancel.queue")
            .deadLetterExchange(failure.getName())
            .deadLetterRoutingKey("order.failed")
            .build();
    Queue failed = QueueBuilder.durable("order.failed.queue").build();
    return new Declarables(
        delayExchange,
        dlx,
        failure,
        delay,
        cancel,
        failed,
        BindingBuilder.bind(delay).to(delayExchange).with("order.delay"),
        BindingBuilder.bind(cancel).to(dlx).with("order.cancel"),
        BindingBuilder.bind(failed).to(failure).with("order.failed"));
  }
}
