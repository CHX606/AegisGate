package com.aegisgate.trade.management.channel;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ChannelModelClientTest {
  private HttpServer server;
  private Channel channel;
  private ChannelModelClient client;
  private ChannelModelDiscovery discovery;
  private final AtomicReference<String> authorization = new AtomicReference<>();

  @BeforeEach
  void setup() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.start();
    ChannelSecrets secrets = new ChannelSecrets(Base64.getEncoder().encodeToString(new byte[32]));
    client = new ChannelModelClient(secrets);
    discovery = new ChannelModelDiscovery(client, new ObjectMapper());
    channel =
        new Channel(
            7,
            "test",
            "http://127.0.0.1:" + server.getAddress().getPort(),
            secrets.encrypt("test-provider-key"),
            1,
            false,
            null,
            null);
  }

  @AfterEach
  void close() {
    server.stop(0);
  }

  @Test
  void discoversUniqueModelsWithDecryptedAuthorizationOnDisabledChannels() {
    route(
        exchange ->
            respond(
                exchange,
                200,
                ("{\"data\":["
                        + "{\"id\":\"模型@1\",\"owned_by\":\"provider\"},"
                        + "{\"id\":\"模型@1\",\"owned_by\":\"duplicate\"},{\"id\":\"second\"}]}")
                    .getBytes(StandardCharsets.UTF_8),
                false));
    var result = discovery.discover(channel);
    assertThat(authorization.get()).isEqualTo("Bearer test-provider-key");
    assertThat(result.count()).isEqualTo(2);
    assertThat(result.models().getFirst())
        .isEqualTo(new ChannelModelDiscovery.RemoteModel("模型@1", "provider"));
    assertThat(result.models().getLast().ownedBy()).isEmpty();
    assertThat(result.latencyMs()).isGreaterThanOrEqualTo(0);
    assertThat(new ChannelProbe(client).run(channel).ok()).isTrue();
  }

  @Test
  void upstreamAuthenticationErrorsDoNotMasqueradeAsEmptyListsOrExposeBodies() {
    route(
        exchange ->
            respond(
                exchange, 401, "private-upstream-body".getBytes(StandardCharsets.UTF_8), false));
    assertThatThrownBy(() -> discovery.discover(channel))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            error -> {
              assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
              assertThat(error.getReason())
                  .contains("HTTP 401")
                  .doesNotContain("private-upstream-body", "test-provider-key");
            });
    assertThat(new ChannelProbe(client).run(channel).ok()).isFalse();
  }

  @Test
  void redirectsAreNotFollowedWithCredentials() {
    AtomicInteger redirected = new AtomicInteger();
    server.createContext(
        "/target",
        exchange -> {
          redirected.incrementAndGet();
          exchange.close();
        });
    route(
        exchange -> {
          exchange.getResponseHeaders().set("Location", channel.baseUrl() + "/target");
          respond(exchange, 302, new byte[0], false);
        });
    assertThatThrownBy(() -> discovery.discover(channel))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            error -> assertThat(error.getReason()).contains("HTTP 302"));
    assertThat(redirected).hasValue(0);
  }

  @Test
  void invalidModelIdsProduceAnExplicitUpstreamError() {
    String payload = "{\"data\":[{\"id\":\"" + "密".repeat(43) + "\"}]}";
    route(exchange -> respond(exchange, 200, payload.getBytes(StandardCharsets.UTF_8), false));
    assertThatThrownBy(() -> discovery.discover(channel))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
  }

  @Test
  void chunkedBodyIsLimitedWithoutTrustingContentLength() {
    route(exchange -> respond(exchange, 200, new byte[ModelResponseBody.MAX_BYTES + 1], true));
    assertThatThrownBy(() -> discovery.discover(channel))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            error -> {
              assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
              assertThat(error.getReason()).contains("2 MiB");
            });
  }

  @Test
  void totalTimeoutIncludesBodyAfterHeadersArrive() {
    route(
        exchange -> {
          exchange.sendResponseHeaders(200, 0);
          exchange.getResponseBody().flush();
          try {
            Thread.sleep(6500);
          } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
          } finally {
            exchange.close();
          }
        });
    long started = System.nanoTime();
    assertThatThrownBy(() -> discovery.discover(channel))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
    assertThat((System.nanoTime() - started) / 1_000_000).isLessThan(6300);
  }

  private void route(HttpHandler handler) {
    server.createContext(
        "/v1/models",
        exchange -> {
          authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
          handler.handle(exchange);
        });
  }

  private void respond(HttpExchange exchange, int status, byte[] bytes, boolean chunked)
      throws IOException {
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, chunked ? 0 : bytes.length);
    try {
      exchange.getResponseBody().write(bytes);
    } catch (IOException exception) {
      if (bytes.length <= ModelResponseBody.MAX_BYTES) throw exception;
    } finally {
      exchange.close();
    }
  }
}
