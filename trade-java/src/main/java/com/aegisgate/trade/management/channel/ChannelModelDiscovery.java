package com.aegisgate.trade.management.channel;

import com.aegisgate.trade.management.model.ModelIdentifiers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ChannelModelDiscovery {
  private final ChannelModelClient client;
  private final ObjectMapper json;

  public ChannelModelDiscovery(ChannelModelClient client, ObjectMapper json) {
    this.client = client;
    this.json = json;
  }

  public Discovery discover(Channel channel) {
    ChannelModelClient.Response response = client.fetch(channel);
    if (response.status() < 200 || response.status() >= 300) {
      throw new ResponseStatusException(
          HttpStatus.BAD_GATEWAY, "Upstream /v1/models returned HTTP " + response.status());
    }
    List<RemoteModel> models = parse(response.body());
    return new Discovery(models, models.size(), response.latencyMs());
  }

  private List<RemoteModel> parse(byte[] body) {
    try {
      JsonNode root = json.readTree(body);
      if (root == null || !root.path("data").isArray())
        throw new IllegalArgumentException("Missing model data");
      var unique = new LinkedHashMap<String, RemoteModel>();
      for (JsonNode value : root.path("data")) {
        RemoteModel model = model(value);
        unique.putIfAbsent(model.id(), model);
      }
      return List.copyOf(unique.values());
    } catch (IOException | IllegalArgumentException exception) {
      throw new ResponseStatusException(
          HttpStatus.BAD_GATEWAY,
          "Upstream returned an invalid model list; expected data[] with valid model IDs");
    }
  }

  private RemoteModel model(JsonNode value) {
    if (!value.path("id").isTextual())
      throw new IllegalArgumentException("Model ID must be a string");
    String id = ModelIdentifiers.requireValid(value.path("id").textValue());
    String owner = value.path("owned_by").isTextual() ? value.path("owned_by").textValue() : "";
    return new RemoteModel(id, owner);
  }

  public record RemoteModel(String id, String ownedBy) {}

  public record Discovery(List<RemoteModel> models, int count, long latencyMs) {}
}
