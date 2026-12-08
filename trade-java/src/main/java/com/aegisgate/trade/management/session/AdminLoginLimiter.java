package com.aegisgate.trade.management.session;

import com.aegisgate.trade.management.tenant.ApiKeys;
import java.util.List;
import java.util.Locale;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class AdminLoginLimiter {
  private static final String CHECK =
      "local pair=tonumber(redis.call('GET',KEYS[1]) or '0'); "
          + "local ip=tonumber(redis.call('GET',KEYS[2]) or '0'); "
          + "if pair>=5 or ip>=30 then return 0 end; return 1";
  private static final String FAIL =
      "for _,key in ipairs(KEYS) do "
          + "local count=redis.call('INCR',key); if count==1 then redis.call('PEXPIRE',key,900000) end; end; return 1";
  private final RedissonClient redis;

  public AdminLoginLimiter(RedissonClient redis) {
    this.redis = redis;
  }

  public void check(String peer, String username) {
    Long allowed =
        redis
            .getScript(StringCodec.INSTANCE)
            .eval(RScript.Mode.READ_ONLY, CHECK, RScript.ReturnType.INTEGER, keys(peer, username));
    if (allowed != 1)
      throw new ResponseStatusException(
          HttpStatus.TOO_MANY_REQUESTS,
          "Too many failed sign-in attempts; try again in 15 minutes");
  }

  public void failed(String peer, String username) {
    redis
        .getScript(StringCodec.INSTANCE)
        .eval(RScript.Mode.READ_WRITE, FAIL, RScript.ReturnType.INTEGER, keys(peer, username));
  }

  public void succeeded(String peer, String username) {
    List<Object> keys = keys(peer, username);
    redis.getKeys().delete(keys.get(0).toString(), keys.get(1).toString());
  }

  private List<Object> keys(String peer, String username) {
    String ip = peer == null ? "unknown" : peer;
    return List.of(
        "ag:admin:login:pair:" + ApiKeys.hash(ip + "\n" + username.toLowerCase(Locale.ROOT)),
        "ag:admin:login:ip:" + ApiKeys.hash(ip));
  }
}
