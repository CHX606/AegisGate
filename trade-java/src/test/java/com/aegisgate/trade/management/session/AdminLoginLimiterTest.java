package com.aegisgate.trade.management.session;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.redisson.api.RKeys;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisException;
import org.redisson.client.codec.StringCodec;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class AdminLoginLimiterTest {
  @Test
  @SuppressWarnings("unchecked")
  void usernameCaseVariantsShareFailureAndResetBuckets() {
    RedissonClient redis = mock(RedissonClient.class);
    RScript script = mock(RScript.class);
    RKeys redisKeys = mock(RKeys.class);
    when(redis.getScript(StringCodec.INSTANCE)).thenReturn(script);
    when(redis.getKeys()).thenReturn(redisKeys);
    when(script.<Long>eval(any(), anyString(), eq(RScript.ReturnType.INTEGER), anyList()))
        .thenReturn(1L);
    AdminLoginLimiter limiter = new AdminLoginLimiter(redis);
    limiter.check("127.0.0.1", "OWNER");
    limiter.failed("127.0.0.1", "Owner");
    limiter.check("127.0.0.1", "owner");
    ArgumentCaptor<List<Object>> captured = ArgumentCaptor.forClass(List.class);
    verify(script, times(3))
        .eval(any(), anyString(), eq(RScript.ReturnType.INTEGER), captured.capture());
    List<List<Object>> calls = captured.getAllValues();
    assertThat(calls.get(0)).isEqualTo(calls.get(1)).isEqualTo(calls.get(2));
    limiter.succeeded("127.0.0.1", "OwNeR");
    verify(redisKeys)
        .delete(calls.getFirst().get(0).toString(), calls.getFirst().get(1).toString());
  }

  @Test
  void exhaustedFailureWindowBlocksBeforePasswordVerification() {
    RedissonClient redis = mock(RedissonClient.class);
    RScript script = mock(RScript.class);
    when(redis.getScript(StringCodec.INSTANCE)).thenReturn(script);
    when(script.<Long>eval(
            eq(RScript.Mode.READ_ONLY), anyString(), eq(RScript.ReturnType.INTEGER), anyList()))
        .thenReturn(0L);
    AdminUserMapper users = mock(AdminUserMapper.class);
    AdminPasswords passwords = mock(AdminPasswords.class);
    AdminLogin login = new AdminLogin(users, passwords, new AdminLoginLimiter(redis));
    assertThatThrownBy(
            () ->
                login.authenticate(new AdminCredentials("owner", "correct-password"), "127.0.0.1"))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception ->
                assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
    verifyNoInteractions(users, passwords);
  }

  @Test
  void unavailableRedisDoesNotAllowAuthentication() {
    RedissonClient redis = mock(RedissonClient.class);
    when(redis.getScript(StringCodec.INSTANCE)).thenThrow(new RedisException("Unavailable"));
    AdminUserMapper users = mock(AdminUserMapper.class);
    AdminPasswords passwords = mock(AdminPasswords.class);
    AdminLogin login = new AdminLogin(users, passwords, new AdminLoginLimiter(redis));
    assertThatThrownBy(
            () ->
                login.authenticate(new AdminCredentials("owner", "correct-password"), "127.0.0.1"))
        .isInstanceOf(RedisException.class);
    verifyNoInteractions(users, passwords);
  }
}
