package cn.addenda.porttrail.server.task;

import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.config.SignatureCountProperties;
import cn.addenda.porttrail.server.entity.SignatureCountEntity;
import cn.addenda.porttrail.server.mapper.EntryPointEntityMapper;
import cn.addenda.porttrail.server.mapper.EntryPointSnapshotEntityMapper;
import cn.addenda.porttrail.server.mapper.SignatureCountEntityMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.util.CollectionUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 「按签名计数清理」的公共实现：每类数据只保留最近 {@code keepCount} 条。
 *
 * <p>循环逻辑：
 * <ol>
 *   <li>查询 {@code count > keepCount} 的签名；</li>
 *   <li>对每个签名按 ID 升序删最老的 {@code count - keepCount} 条，同一事务里删子表、快照，
 *       并按实际删除行数递减计数；</li>
 *   <li>每次调度按自己的间隔注册到项目线程池，不用 {@code @Scheduled}。</li>
 * </ol>
 *
 * <p>不主动 flush 计数缓冲：{@code t_signature_count} 可能略滞后于真实行数，
 * 最多是把这类数据的清理延误到下一次清理，不会多删。
 *
 * <p>并发：多实例同时清理同一批行时按实际删除行数递减，计数不会多减；查询到的行已被别的实例删掉时
 * affected 为 0，循环退出。计数虚高（真实行数不足）时把计数对齐为 0，避免空转。
 *
 * <p>一致性：计数低估（Redis 丢失/同步失败）只会少删（多留数据），由保留期清理兜底。
 *
 * @param <R> 主表记录类型
 * @author addenda
 */
@Slf4j
public abstract class AbstractSignatureCleanupTask<R> implements SmartInitializingSingleton {

  @Autowired
  private ThreadPoolTaskScheduler taskScheduler;

  @Autowired
  protected SignatureCountProperties properties;

  @Autowired
  private SignatureCountEntityMapper signatureCountEntityMapper;

  @Autowired
  private PlatformTransactionHelper transactionHelper;

  @Autowired
  private EntryPointEntityMapper entryPointEntityMapper;

  @Autowired
  private EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper;

  /**
   * 计数表的 source。
   */
  public abstract String source();

  /**
   * 每个签名保留的最近条数；小于等于 0 表示不清理。
   */
  public abstract long keepCount();

  /**
   * 清理间隔，单位 ms；小于等于 0 表示不调度。
   */
  public abstract long cleanupIntervalMs();

  /**
   * 按签名取最老的一批，只取删除需要的列。
   */
  protected abstract List<R> queryOldestBySignature(String signatureHash, int limit);

  protected abstract Long getId(R record);

  /**
   * 子表（响应）的关联键，没有子表返回 null。
   */
  protected abstract String getExecutionId(R record);

  protected abstract Long getSnapshotId(R record);

  protected abstract int physicalDeleteMainByIdList(List<Long> idList);

  /**
   * 删除子表（如响应），并把子表数据引用的快照 ID 追加到 snapshotIdList。默认没有子表。
   */
  protected void physicalDeleteChildRows(List<String> executionIdList, List<Long> snapshotIdList) {
  }

  @Override
  public void afterSingletonsInstantiated() {
    long keepCount = keepCount();
    long cleanupIntervalMs = cleanupIntervalMs();
    if (keepCount <= 0 || cleanupIntervalMs <= 0) {
      log.info("signature cleanup [{}] is disabled, keepCount: [{}], cleanupIntervalMs: [{}].",
              source(), keepCount, cleanupIntervalMs);
      return;
    }
    taskScheduler.scheduleAtFixedRate(this::cleanupQuietly, Duration.ofMillis(cleanupIntervalMs));
    log.info("signature cleanup [{}] scheduled, keepCount: [{}], cleanupIntervalMs: [{}].",
            source(), keepCount, cleanupIntervalMs);
  }

  private void cleanupQuietly() {
    try {
      cleanup();
    } catch (Throwable t) {
      log.error("signature cleanup [{}] failed.", source(), t);
    }
  }

  /**
   * 清理一轮。
   *
   * @return 删除的主表行数
   */
  public int cleanup() {
    long keepCount = keepCount();
    if (keepCount <= 0) {
      return 0;
    }

    int batchSize = properties.getBatchSize();
    int maxBatches = properties.getMaxBatches();
    int totalDeleted = 0;

    for (int batchIndex = 0; batchIndex < maxBatches; batchIndex++) {
      List<SignatureCountEntity> candidates = signatureCountEntityMapper.queryExceeded(source(), keepCount, batchSize);
      if (CollectionUtils.isEmpty(candidates)) {
        break;
      }

      int deletedInThisRound = 0;
      for (SignatureCountEntity candidate : candidates) {
        deletedInThisRound += cleanupCandidate(candidate, keepCount, batchSize);
      }
      totalDeleted += deletedInThisRound;

      if (candidates.size() < batchSize) {
        break;
      }
      // 候选的计数都虚高（真实行数已不足），本轮一条没删，下一轮也会是同样结果，直接退出
      if (deletedInThisRound == 0) {
        break;
      }
    }

    log.info("signature cleanup [{}] finished, deleted: [{}].", source(), totalDeleted);
    return totalDeleted;
  }

  private int cleanupCandidate(SignatureCountEntity candidate, long keepCount, int batchSize) {
    long excess = candidate.getCount() - keepCount;
    if (excess <= 0) {
      return 0;
    }

    String signatureHash = candidate.getSignatureHash();
    int deleted = 0;
    while (excess > 0) {
      int limit = (int) Math.min(excess, batchSize);
      List<R> recordList = queryOldestBySignature(signatureHash, limit);
      if (CollectionUtils.isEmpty(recordList)) {
        // 计数虚高（例如 Redis 增量丢过）：对齐为 0；并发新增会通过 Redis 增量重新累加
        transactionHelper.doTransaction(() ->
                signatureCountEntityMapper.decrement(source(), signatureHash, candidate.getCount()));
        break;
      }

      AtomicInteger deletedCount = new AtomicInteger();
      transactionHelper.doTransaction(() -> deletedCount.set(deleteBatch(signatureHash, recordList)));
      deleted += deletedCount.get();
      excess -= deletedCount.get();

      if (recordList.size() < limit || deletedCount.get() == 0) {
        break;
      }
    }
    return deleted;
  }

  private int deleteBatch(String signatureHash, List<R> recordList) {
    List<Long> idList = new ArrayList<>(recordList.size());
    List<String> executionIdList = new ArrayList<>(recordList.size());
    List<Long> snapshotIdList = new ArrayList<>(recordList.size());
    for (R record : recordList) {
      idList.add(getId(record));
      String executionId = getExecutionId(record);
      if (executionId != null) {
        executionIdList.add(executionId);
      }
      Long snapshotId = getSnapshotId(record);
      if (snapshotId != null) {
        snapshotIdList.add(snapshotId);
      }
    }

    // 所有删除都按 id 升序，避免并发清理以不同顺序锁同一批行导致死锁
    Collections.sort(idList);

    int deleted;
    if (executionIdList.isEmpty()) {
      deleted = physicalDeleteMainByIdList(idList);
    } else {
      physicalDeleteChildRows(executionIdList, snapshotIdList);
      deleted = physicalDeleteMainByIdList(idList);
    }

    if (!snapshotIdList.isEmpty()) {
      // 子表（响应）的快照 ID 是后追加的，这里统一排序后再删
      Collections.sort(snapshotIdList);
      entryPointEntityMapper.physicalDeleteBySnapshotIdList(snapshotIdList);
      entryPointSnapshotEntityMapper.physicalDeleteByIdList(snapshotIdList);
    }

    if (deleted > 0) {
      signatureCountEntityMapper.decrement(source(), signatureHash, deleted);
    }
    return deleted;
  }

}
