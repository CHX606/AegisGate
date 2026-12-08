package com.aegisgate.trade.management.channel;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ChannelSecrets {
  private final SecretKeySpec key;
  private final SecureRandom random = new SecureRandom();

  public ChannelSecrets(@Value("${aegisgate.config-encryption-key}") String configured) {
    byte[] bytes = configured.isBlank() ? null : Base64.getDecoder().decode(configured);
    if (bytes != null && bytes.length != 32)
      throw new IllegalArgumentException("CONFIG_ENCRYPTION_KEY requires 32 bytes");
    key = bytes == null ? null : new SecretKeySpec(bytes, "AES");
  }

  public String encrypt(String plaintext) {
    byte[] nonce = new byte[12];
    random.nextBytes(nonce);
    byte[] encrypted =
        crypt(Cipher.ENCRYPT_MODE, nonce, plaintext.getBytes(StandardCharsets.UTF_8));
    return Base64.getEncoder()
        .encodeToString(
            ByteBuffer.allocate(12 + encrypted.length).put(nonce).put(encrypted).array());
  }

  public String decrypt(String encoded) {
    ByteBuffer buffer = ByteBuffer.wrap(Base64.getDecoder().decode(encoded));
    if (buffer.remaining() < 28)
      throw new IllegalArgumentException("Invalid encrypted channel secret");
    byte[] nonce = new byte[12];
    buffer.get(nonce);
    byte[] encrypted = new byte[buffer.remaining()];
    buffer.get(encrypted);
    return new String(crypt(Cipher.DECRYPT_MODE, nonce, encrypted), StandardCharsets.UTF_8);
  }

  private byte[] crypt(int operation, byte[] nonce, byte[] input) {
    if (key == null)
      throw new IllegalStateException(
          "CONFIG_ENCRYPTION_KEY must be configured before storing API keys");
    try {
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(operation, key, new GCMParameterSpec(128, nonce));
      return cipher.doFinal(input);
    } catch (GeneralSecurityException exception) {
      throw new IllegalStateException("Channel secret encryption operation failed", exception);
    }
  }
}
