package com.aegisgate.trade.management.channel;

import org.springframework.stereotype.Service;

@Service
public class ChannelProbe {
  private final ChannelModelClient client;

  public ChannelProbe(ChannelModelClient client) {
    this.client = client;
  }

  public Result run(Channel channel) {
    ChannelModelClient.Response response = client.fetch(channel);
    return new Result(
        response.status() >= 200 && response.status() < 300,
        response.status(),
        response.latencyMs(),
        "Upstream returned HTTP " + response.status());
  }

  public record Result(boolean ok, int status, long latencyMs, String message) {}
}
