package com.aegisgate.trade.management.channel;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ChannelModelClient {
  private final ChannelSecrets secrets;
  private final HttpClient client =
      HttpClient.newBuilder()
          .connectTimeout(Duration.ofSeconds(3))
          .followRedirects(HttpClient.Redirect.NEVER)
          .build();

  public ChannelModelClient(ChannelSecrets secrets) {
    this.secrets = secrets;
  }

  public Response fetch(Channel channel) {
    long started = System.nanoTime();
    ModelResponseBody body = new ModelResponseBody();
    CompletableFuture<HttpResponse<Void>> pending =
        client.sendAsync(request(channel), handler(body));
    HttpResponse<Void> response = await(pending);
    return new Response(
        response.statusCode(), body.bytes(), (System.nanoTime() - started) / 1_000_000);
  }

  private HttpRequest request(Channel channel) {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create(channel.baseUrl() + "/v1/models"))
            .timeout(Duration.ofSeconds(5))
            .header("Accept", "application/json")
            .GET();
    if (channel.hasApiKey())
      request.header("Authorization", "Bearer " + secrets.decrypt(channel.apiKeyCiphertext()));
    return request.build();
  }

  private HttpResponse.BodyHandler<Void> handler(ModelResponseBody body) {
    return info -> {
      if (info.headers().firstValueAsLong("Content-Length").orElse(0)
          > ModelResponseBody.MAX_BYTES) {
        throw ModelResponseBody.tooLarge();
      }
      return HttpResponse.BodyHandlers.ofByteArrayConsumer(body).apply(info);
    };
  }

  private HttpResponse<Void> await(CompletableFuture<HttpResponse<Void>> pending) {
    try {
      return pending.get(5, TimeUnit.SECONDS);
    } catch (TimeoutException exception) {
      pending.cancel(true);
      throw timeout();
    } catch (InterruptedException exception) {
      pending.cancel(true);
      Thread.currentThread().interrupt();
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "Upstream model request interrupted", exception);
    } catch (ExecutionException exception) {
      throw failure(exception.getCause());
    }
  }

  private ResponseStatusException failure(Throwable cause) {
    for (Throwable current = cause; current != null; current = current.getCause()) {
      if (current instanceof ResponseStatusException status) return status;
      if (current instanceof HttpTimeoutException) return timeout();
    }
    return new ResponseStatusException(
        HttpStatus.BAD_GATEWAY, "Could not read the upstream model list", cause);
  }

  private ResponseStatusException timeout() {
    return new ResponseStatusException(
        HttpStatus.GATEWAY_TIMEOUT, "Upstream model request timed out after 5 seconds");
  }

  public record Response(int status, byte[] body, long latencyMs) {}
}
