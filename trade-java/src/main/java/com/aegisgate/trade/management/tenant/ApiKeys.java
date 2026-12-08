package com.aegisgate.trade.management.tenant;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

@Component
public class ApiKeys {
  private final SecureRandom random = new SecureRandom();

  public String generate() {
    byte[] entropy = new byte[32];
    random.nextBytes(entropy);
    return "ag-" + Base64.getUrlEncoder().withoutPadding().encodeToString(entropy);
  }

  public static String hash(String key) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is required", exception);
    }
  }
}
