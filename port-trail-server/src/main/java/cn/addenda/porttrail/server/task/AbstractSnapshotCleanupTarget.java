package cn.addenda.porttrail.server.task;

import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.mapper.EntryPointEntityMapper;
import cn.addenda.porttrail.server.mapper.EntryPointSnapshotEntityMapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 「主表 + 本次独有的 entry_point 快照」这类清理目标的公共实现。
 *
 * <p>每次执行写入主表时，都会在同一个事务里写一条<b>本次独有</b>的
 * {@code t_entry_point_snapshot_entity}（以及它下面的 {@code t_entry_point_entity}），
 * 所以删主表数据时要把这些快照一起删掉，否则快照会无限累积。
 * {@code handleDbConfig} 写的快照不在这些 ID 集合里，不会被误删。
 *
 * <p>子类只需提供：怎么按 ID 升序取最小的一批、怎么按 ID 删主表（含子表）。
 *
 * @param <R> 主表记录类型
 * @author addenda
 */
public abstract class AbstractSnapshotCleanupTarget<R> implements CleanupTarget<R> {

  private final PlatformTransactionHelper transactionHelper;

  private final EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper;

  private final EntryPointEntityMapper entryPointEntityMapper;

  /**
   * 依赖由 {@code CleanupTargetConfig} 统一装配；target 不作为 Bean 被扫描，所以用构造器注入
   */
  protected AbstractSnapshotCleanupTarget(PlatformTransactionHelper transactionHelper,
                                          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
                                          EntryPointEntityMapper entryPointEntityMapper) {
    this.transactionHelper = transactionHelper;
    this.entryPointSnapshotEntityMapper = entryPointSnapshotEntityMapper;
    this.entryPointEntityMapper = entryPointEntityMapper;
  }

  @Override
  public int physicalDeleteBatch(List<R> recordList) {
    List<Long> idList = new ArrayList<>(recordList.size());
    List<Long> snapshotIdList = new ArrayList<>(recordList.size());
    for (R record : recordList) {
      idList.add(getId(record));
      Long snapshotId = getSnapshotId(record);
      if (snapshotId != null) {
        snapshotIdList.add(snapshotId);
      }
    }

    // 所有删除都按 id 升序，避免并发清理以不同顺序锁同一批行导致死锁
    Collections.sort(idList);
    Collections.sort(snapshotIdList);

    AtomicInteger deletedCount = new AtomicInteger();
    transactionHelper.doTransaction(() ->
            deletedCount.set(physicalDeleteByIdList(recordList, idList, snapshotIdList)));
    return deletedCount.get();
  }

  /**
   * 没有外键约束，先删主表再删快照只是让失败时的现场更直观。
   */
  private int physicalDeleteByIdList(List<R> recordList, List<Long> idList, List<Long> snapshotIdList) {
    int deleted = physicalDeleteMainByIdList(idList);
    afterPhysicalDeleteMainByIdList(recordList);
    if (!snapshotIdList.isEmpty()) {
      entryPointEntityMapper.physicalDeleteBySnapshotIdList(snapshotIdList);
      entryPointSnapshotEntityMapper.physicalDeleteByIdList(snapshotIdList);
    }
    return deleted;
  }

  /**
   * 主表删除后的扩展点，和主表删除在同一个事务里。默认空实现。
   * <p>
   * servlet 请求用它按签名递减计数：Redis 不在事务里，事务回滚时最多是计数低估（数据多留），不会被多删。
   */
  protected void afterPhysicalDeleteMainByIdList(List<R> recordList) {
  }

  protected abstract Long getId(R record);

  protected abstract Long getSnapshotId(R record);

  /**
   * 删除主表及其子表（不含 entry_point 快照），返回删除的主记录数；在调用方事务里执行。
   */
  protected abstract int physicalDeleteMainByIdList(List<Long> idList);

}
