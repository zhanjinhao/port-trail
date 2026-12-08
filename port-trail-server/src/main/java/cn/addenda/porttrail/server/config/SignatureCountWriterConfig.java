package cn.addenda.porttrail.server.config;

import cn.addenda.component.cache.helper.CacheHelper;
import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.helper.DbSignatureCountWriter;
import cn.addenda.porttrail.server.helper.RedisSignatureCountWriter;
import cn.addenda.porttrail.server.helper.SignatureCountWriter;
import cn.addenda.porttrail.server.mapper.SignatureCountEntityMapper;
import io.lettuce.core.cluster.api.StatefulRedisClusterConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * 按 {@code port-trail.task.signature-count.write-mode} 装配唯一的 {@link SignatureCountWriter}。
 *
 * <p>取代原来两个实现类上的 {@code @ConditionalOnProperty}，配置有问题时在启动阶段直接失败：
 * <ul>
 *   <li>{@code write-mode} 缺失或为空：抛 {@link IllegalStateException}；</li>
 *   <li>{@code write-mode} 不是 {@code redis} / {@code db}：抛 {@link IllegalStateException}；</li>
 *   <li>{@code write-mode=redis} 时 flush 配置缺失或非法：同样在启动时失败。</li>
 * </ul>
 * {@code write-mode=db} 只要求 {@code write-mode} 本身，redis 专属配置不会被读取。
 *
 * @author addenda
 */
@Configuration
public class SignatureCountWriterConfig {

  static final String WRITE_MODE_KEY = "port-trail.task.signature-count.write-mode";

  private static final String REDIS_FLUSH_INTERVAL_MS_KEY =
          "port-trail.task.signature-count.redis.flush-interval-ms";

  private static final String REDIS_FLUSH_LOCK_TTL_MS_KEY =
          "port-trail.task.signature-count.redis.flush-lock-ttl-ms";

  @Bean
  public SignatureCountWriter signatureCountWriter(
          Environment environment,
          ThreadPoolTaskScheduler taskScheduler,
          StatefulRedisClusterConnection<String, String> connection,
          CacheHelper<String> cacheHelper,
          SignatureCountEntityMapper signatureCountEntityMapper,
          PlatformTransactionHelper transactionHelper) {
    String writeMode = requiredString(environment, WRITE_MODE_KEY);
    switch (writeMode) {
      case "redis":
        return new RedisSignatureCountWriter(taskScheduler, connection, cacheHelper,
                signatureCountEntityMapper, transactionHelper,
                requiredLong(environment, REDIS_FLUSH_INTERVAL_MS_KEY),
                requiredLong(environment, REDIS_FLUSH_LOCK_TTL_MS_KEY));
      case "db":
        return new DbSignatureCountWriter(signatureCountEntityMapper, transactionHelper);
      default:
        throw new IllegalStateException("illegal " + WRITE_MODE_KEY + ": [" + writeMode
                + "], must be [redis] or [db].");
    }
  }

  private static String requiredString(Environment environment, String key) {
    String value = environment.getProperty(key);
    if (value == null || value.trim().isEmpty()) {
      throw new IllegalStateException("missing required config: " + key + ".");
    }
    return value.trim();
  }

  private static long requiredLong(Environment environment, String key) {
    String value = requiredString(environment, key);
    try {
      return Long.parseLong(value);
    } catch (NumberFormatException e) {
      throw new IllegalStateException("illegal " + key + ": [" + value + "].", e);
    }
  }

}
