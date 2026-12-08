package com.aegisgate.trade.management.channel;

import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ChannelService {
  private final ChannelMapper channels;
  private final ChannelSecrets secrets;

  public ChannelService(ChannelMapper channels, ChannelSecrets secrets) {
    this.channels = channels;
    this.secrets = secrets;
  }

  @Transactional
  public Channel create(ChannelInput body) {
    channels.insert(body, normalizeUrl(body.baseUrl()), secret(body, null));
    return channels.find(channels.lastId());
  }

  @Transactional
  public Channel update(long id, ChannelInput body) {
    Channel existing = require(id);
    channels.update(
        id, body, normalizeUrl(body.baseUrl()), secret(body, existing.apiKeyCiphertext()));
    return require(id);
  }

  public Channel require(long id) {
    Channel channel = channels.find(id);
    if (channel == null)
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Channel not found");
    return channel;
  }

  private String secret(ChannelInput body, String previous) {
    if (body.clearApiKey()) return null;
    if (body.apiKey() == null || body.apiKey().isBlank()) return previous;
    if (body.apiKey().contains("\r") || body.apiKey().contains("\n")) {
      throw new IllegalArgumentException("Invalid API key");
    }
    return secrets.encrypt(body.apiKey().strip());
  }

  public static String normalizeUrl(String value) {
    URI uri = URI.create(value.strip());
    if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
        || uri.getHost() == null
        || uri.getUserInfo() != null
        || uri.getRawQuery() != null
        || uri.getRawFragment() != null) {
      throw new IllegalArgumentException("An HTTP(S) base URL without credentials is required");
    }
    String result = uri.toString().replaceAll("/+$", "");
    return result.endsWith("/v1") ? result.substring(0, result.length() - 3) : result;
  }
}
