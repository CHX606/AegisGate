package com.aegisgate.trade.management.system;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/system")
public class SystemController {
  private final String gatewayUrl;
  private final String adminToken;
  private final ObjectMapper json;
  private final HttpClient client =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

  public SystemController(
      @Value("${aegisgate.gateway-url}") String url,
      @Value("${aegisgate.admin-token}") String token,
      ObjectMapper json) {
    this.gatewayUrl = url.replaceAll("/+$", "");
    this.adminToken = token;
    this.json = json;
  }

  @GetMapping
  public Map<String, Object> get() {
    var healthFuture = request("/readyz");
    var nodesFuture = request("/internal/nodes");
    try {
      HttpResponse<String> health = healthFuture.get();
      HttpResponse<String> nodes = nodesFuture.get();
      JsonNode nodeList =
          nodes.statusCode() == 200 ? json.readTree(nodes.body()) : json.createArrayNode();
      return Map.of(
          "gateway",
          Map.of("ok", health.statusCode() == 200, "status", health.statusCode()),
          "nodes",
          nodeList,
          "currency",
          "USD",
          "configRefreshSeconds",
          5);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Gateway status request interrupted", exception);
    } catch (ExecutionException | IOException exception) {
      return Map.of(
          "gateway",
          Map.of("ok", false, "status", 503, "message", "Gateway is temporarily unavailable"),
          "nodes",
          List.of(),
          "currency",
          "USD");
    }
  }

  private CompletableFuture<HttpResponse<String>> request(String path) {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(gatewayUrl + path))
            .timeout(Duration.ofSeconds(3))
            .header("X-Admin-Token", adminToken)
            .GET()
            .build();
    return client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
  }
}
