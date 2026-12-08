package com.aegisgate.trade.management.channel;

import java.io.ByteArrayOutputStream;
import java.util.Optional;
import java.util.function.Consumer;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class ModelResponseBody implements Consumer<Optional<byte[]>> {
  static final int MAX_BYTES = 2 * 1024 * 1024;
  private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();

  @Override
  public void accept(Optional<byte[]> value) {
    value.ifPresent(this::append);
  }

  private void append(byte[] chunk) {
    if (chunk.length > MAX_BYTES - buffer.size()) throw tooLarge();
    buffer.writeBytes(chunk);
  }

  byte[] bytes() {
    return buffer.toByteArray();
  }

  static ResponseStatusException tooLarge() {
    return new ResponseStatusException(
        HttpStatus.BAD_GATEWAY, "Upstream model response exceeds 2 MiB");
  }
}
