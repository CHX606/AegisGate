package com.aegisgate.trade.management.session;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminPasswords {
  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);
  private final String missingUserHash = encoder.encode(UUID.randomUUID().toString());

  public String hash(String password) {
    if (!acceptable(password)) {
      throw new IllegalArgumentException(
          "Password requires 8–72 UTF-8 bytes and must not be blank");
    }
    return encoder.encode(password);
  }

  public boolean matches(String password, String hash) {
    if (!acceptable(password)) return false;
    return encoder.matches(password, hash == null ? missingUserHash : hash);
  }

  public static boolean acceptable(String password) {
    if (password == null
        || password.isBlank()
        || !StandardCharsets.UTF_8.newEncoder().canEncode(password)) {
      return false;
    }
    int bytes = password.getBytes(StandardCharsets.UTF_8).length;
    return bytes >= 8 && bytes <= 72;
  }
}
