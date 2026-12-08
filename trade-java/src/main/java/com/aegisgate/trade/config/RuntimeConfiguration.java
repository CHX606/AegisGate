package com.aegisgate.trade.config;

import cn.hutool.core.lang.Snowflake;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
public class RuntimeConfiguration {
  @Bean(destroyMethod = "shutdown")
  RedissonClient redisson(
      @Value("${aegisgate.redis-host}") String host, @Value("${aegisgate.redis-port}") int port) {
    Config config = new Config();
    config.useSingleServer().setAddress("redis://" + host + ":" + port);
    return Redisson.create(config);
  }

  @Bean
  Snowflake snowflake(@Value("${aegisgate.snowflake-worker-id}") long workerId) {
    if (workerId < 0 || workerId > 31) {
      throw new IllegalArgumentException("SNOWFLAKE_WORKER_ID must be 0..31");
    }
    return new Snowflake(workerId, 0);
  }

  @Bean
  ThreadPoolTaskScheduler taskScheduler() {
    ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
    scheduler.setPoolSize(3);
    scheduler.setThreadNamePrefix("trade-recovery-");
    return scheduler;
  }
}
