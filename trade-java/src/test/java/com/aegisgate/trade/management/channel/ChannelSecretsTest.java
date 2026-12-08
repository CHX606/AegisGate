package com.aegisgate.trade.management.channel;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class ChannelSecretsTest {
  private final ChannelSecrets secrets =
      new ChannelSecrets(Base64.getEncoder().encodeToString(new byte[32]));

  @Test
  void randomizedCiphertextRoundTripsAndTamperingFails() {
    String first = secrets.encrypt("provider-secret");
    String second = secrets.encrypt("provider-secret");
    assertThat(first).isNotEqualTo(second).doesNotContain("provider-secret");
    assertThat(secrets.decrypt(first)).isEqualTo("provider-secret");
    byte[] changed = Base64.getDecoder().decode(first);
    changed[changed.length - 1] ^= 1;
    assertThatThrownBy(() -> secrets.decrypt(Base64.getEncoder().encodeToString(changed)))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void secretsNeverAppearInChannelJson() throws Exception {
    Channel channel =
        new Channel(1, "Primary", "https://example.com", "private-ciphertext", 1, true, null, null);
    String json = new ObjectMapper().writeValueAsString(channel);
    assertThat(json)
        .doesNotContain("private-ciphertext", "apiKeyCiphertext")
        .contains("\"hasApiKey\":true", "\"id\":\"1\"");
  }

  @Test
  void missingKeyFailsAndBaseUrlsCannotContainCredentials() {
    assertThatThrownBy(() -> new ChannelSecrets("").encrypt("secret"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("CONFIG_ENCRYPTION_KEY");
    assertThat(ChannelService.normalizeUrl("https://example.com/v1/"))
        .isEqualTo("https://example.com");
    assertThatThrownBy(() -> ChannelService.normalizeUrl("https://key@example.com"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> ChannelService.normalizeUrl("file:///etc/passwd"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
