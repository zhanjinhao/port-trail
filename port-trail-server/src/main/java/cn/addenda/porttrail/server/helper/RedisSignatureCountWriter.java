package cn.addenda.porttrail.server.helper;

import cn.addenda.component.cache.helper.CacheHelper;
import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.mapper.SignatureCountEntityMapper;
import io.lettuce.core.cluster.api.StatefulRedisClusterConnection;
import io.lettuce.core.cluster.api.sync.RedisAdvancedClusterCommands;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 签名计数的 Redis 写缓冲（{@code write-mode=redis}），由
 * {@link cn.addenda.porttrail.server.config.SignatureCountWriterConfig} 装配。
 *
 * <p>计数变更走 Redis 的 {@code HINCRBY}（单个 hash，field = {@code source|signatureHash}），
 * 由定时任务调用 {@link #flush()} 落到 {@code t_signature_count}，避免每条数据都 update MySQL。
 *
 * <p><b>一致性约定</b>（宁可低估、不可高估）：
 * <ul>
 *   <li>写入方：DB 行提交成功之后才 {@code +1}；删除数据时按实际删除行数 {@code -n}。Redis 不可用时只记日志，
 *       结果是<b>低估</b>，数据会多留，但不会被多删；</li>
 *   <li>同步方：先 {@code HINCRBY -delta} 把增量「取走」，再更新 MySQL；MySQL 失败就把 delta 回补。
 *       进程在两步之间崩溃时会丢一个 delta → 低估，下次清理少删几条，等待下一轮或按 expireAt 清理兜底。</li>
 * </ul>
 *
 * <p><b>并发</b>：多实例同时 flush 会重复取同一个 delta，所以用 {@code setnx} 锁串行化；
 * 锁 TTL 兜底实例崩溃。锁只保护 flush，不阻塞业务线程的 {@code HINCRBY}（原子操作，可并发）。
 *
 * @author addenda
 */
@Slf4j
public class RedisSignatureCountWriter implements SignatureCountWriter, SmartInitializingSingleton {

  static final String PENDING_KEY = "port-trail:signature-count:pending";

  private static final String FLUSH_LOCK_KEY = "port-trail:signature-count:flush-lock";

  private static final String FIELD_SEPARATOR = "|";

  private final ThreadPoolTaskScheduler taskScheduler;

  private final RedisAdvancedClusterCommands<String, String> commands;

  private final CacheHelper<String> cacheHelper;

  private final SignatureCountEntityMapper signatureCountEntityMapper;

  private final PlatformTransactionHelper transactionHelper;

  /**
   * 增量落库间隔，单位 ms；小于等于 0 表示不同步（测试用）。必须在 application.yml 里配置。
   */
  private final long flushIntervalMs;

  /**
   * flush 分布式锁的 TTL，单位 ms。必须大于一次 flush 的最长耗时，必须在 application.yml 里配置。
   */
  private final long flushLockTtlMs;

  public RedisSignatureCountWriter(ThreadPoolTaskScheduler taskScheduler,
                                   StatefulRedisClusterConnection<String, String> connection,
                                   CacheHelper<String> cacheHelper,
                                   SignatureCountEntityMapper signatureCountEntityMapper,
                                   PlatformTransactionHelper transactionHelper,
                                   long flushIntervalMs,
                                   long flushLockTtlMs) {
    this.taskScheduler = taskScheduler;
    this.commands = connection.sync();
    this.cacheHelper = cacheHelper;
    this.signatureCountEntityMapper = signatureCountEntityMapper;
    this.transactionHelper = transactionHelper;
    this.flushIntervalMs = flushIntervalMs;
    this.flushLockTtlMs = flushLockTtlMs;
    log.info("signature count writer mode: redis.");
  }

  /**
   * 缓冲实现自己注册定时落库，不依赖外部任务。
   */
  @Override
  public void afterSingletonsInstantiated() {
    if (flushIntervalMs <= 0) {
      log.info("signature count flush is disabled, flush-interval-ms: [{}].", flushIntervalMs);
      return;
    }
    taskScheduler.scheduleAtFixedRate(this::flushQuietly, Duration.ofMillis(flushIntervalMs));
    log.info("signature count flush scheduled, flush-interval-ms: [{}].", flushIntervalMs);
  }

  /**
   * 累加增量（删除时为负）。失败只记日志，不影响主流程。
   */
  @Override
  public void addDelta(String source, String signatureHash, long delta) {
    if (delta == 0) {
      return;
    }
    try {
      commands.hincrby(PENDING_KEY, field(source, signatureHash), delta);
    } catch (Throwable t) {
      log.error("add signature count delta failed, source: [{}], signatureHash: [{}], delta: [{}].",
              source, signatureHash, delta, t);
    }
  }

  private void flushQuietly() {
    try {
      flush();
    } catch (Throwable t) {
      log.error("flush signature count failed.", t);
    }
  }

  /**
   * 把 Redis 里的增量同步到 MySQL。拿不到锁（其它实例正在同步）时直接返回。
   * <p>
   * 只由本类自己的定时任务调用，不对外暴露。
   */
  private void flush() {
    if (!tryLock()) {
      return;
    }
    try {
      doFlush();
    } finally {
      try {
        cacheHelper.delete(FLUSH_LOCK_KEY);
      } catch (Throwable t) {
        log.error("release signature count flush lock failed.", t);
      }
    }
  }

  private boolean tryLock() {
    try {
      return cacheHelper.setnx(FLUSH_LOCK_KEY, "1", flushLockTtlMs, TimeUnit.MILLISECONDS);
    } catch (Throwable t) {
      log.error("acquire signature count flush lock failed.", t);
      return false;
    }
  }

  private void doFlush() {
    Map<String, String> pendingMap;
    try {
      pendingMap = commands.hgetall(PENDING_KEY);
    } catch (Throwable t) {
      log.error("read pending signature count failed.", t);
      return;
    }
    for (Map.Entry<String, String> entry : pendingMap.entrySet()) {
      flushOne(entry.getKey(), entry.getValue());
    }
  }

  private void flushOne(String field, String value) {
    long delta;
    try {
      delta = Long.parseLong(value);
    } catch (NumberFormatException e) {
      log.error("illegal pending signature count value: [{}], field: [{}].", value, field, e);
      return;
    }
    if (delta == 0) {
      return;
    }
    int separatorIndex = field.indexOf(FIELD_SEPARATOR);
    if (separatorIndex <= 0) {
      log.error("illegal pending signature count field: [{}].", field);
      return;
    }
    String source = field.substring(0, separatorIndex);
    String signatureHash = field.substring(separatorIndex + 1);

    try {
      // 先取走再落库：落库失败或进程崩溃最多低估，不会重复累加
      commands.hincrby(PENDING_KEY, field, -delta);
      // flush 在调度线程上执行，没有外层事务，由 Spring 显式开启并提交
      transactionHelper.doTransaction(() ->
              signatureCountEntityMapper.upsertDelta(source, signatureHash, delta));
    } catch (Throwable t) {
      try {
        commands.hincrby(PENDING_KEY, field, delta);
      } catch (Throwable t2) {
        log.error("flush signature count failed and restore pending signature count failed, field: [{}], delta: [{}].", field, delta, t2);
      }
      log.error("flush signature count failed, field: [{}], delta: [{}].", field, delta, t);
    }
  }

  static String field(String source, String signatureHash) {
    return source + FIELD_SEPARATOR + signatureHash;
  }

}
