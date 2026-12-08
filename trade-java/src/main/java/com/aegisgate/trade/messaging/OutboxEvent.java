package com.aegisgate.trade.messaging;

public record OutboxEvent(long id, String eventKey, String eventType, String payload) {}
