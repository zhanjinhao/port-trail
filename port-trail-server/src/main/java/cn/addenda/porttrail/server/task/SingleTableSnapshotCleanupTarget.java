package cn.addenda.porttrail.server.task;

import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.mapper.EntryPointEntityMapper;
import cn.addenda.porttrail.server.mapper.EntryPointSnapshotEntityMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Function;

/**
 * 「单张主表 + 快照」类型的清理目标：HttpClient / Servlet / Redis 的执行记录都是这种形态。
 *
 * <p>由 {@code CleanupTargetConfig} 用各表 Mapper 的方法引用组装，不用为每张表写一个类。
 *
 * @param <R> 主表记录类型
 * @author addenda
 */
public class SingleTableSnapshotCleanupTarget<R> extends AbstractSnapshotCleanupTarget<R> {

  private final String name;

  private final Function<Integer, List<R>> queryOldestFunction;

  private final Function<List<Long>, Integer> physicalDeleteByIdList;

  private final Function<R, Long> idGetter;

  private final Function<R, Long> snapshotIdGetter;

  private final Function<R, LocalDateTime> recordTimeGetter;

  public SingleTableSnapshotCleanupTarget(String name,
                                          Function<Integer, List<R>> queryOldestFunction,
                                          Function<List<Long>, Integer> physicalDeleteByIdList,
                                          Function<R, Long> idGetter,
                                          Function<R, Long> snapshotIdGetter,
                                          Function<R, LocalDateTime> recordTimeGetter,
                                          PlatformTransactionHelper transactionHelper,
                                          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
                                          EntryPointEntityMapper entryPointEntityMapper) {
    super(transactionHelper, entryPointSnapshotEntityMapper, entryPointEntityMapper);
    this.name = name;
    this.queryOldestFunction = queryOldestFunction;
    this.physicalDeleteByIdList = physicalDeleteByIdList;
    this.idGetter = idGetter;
    this.snapshotIdGetter = snapshotIdGetter;
    this.recordTimeGetter = recordTimeGetter;
  }

  @Override
  public String name() {
    return name;
  }

  @Override
  public LocalDateTime getRecordTime(R record) {
    return recordTimeGetter.apply(record);
  }

  @Override
  public List<R> queryOldest(int limit) {
    return queryOldestFunction.apply(limit);
  }

  @Override
  protected Long getId(R record) {
    return idGetter.apply(record);
  }

  @Override
  protected Long getSnapshotId(R record) {
    return snapshotIdGetter.apply(record);
  }

  @Override
  protected int physicalDeleteMainByIdList(List<Long> idList) {
    return physicalDeleteByIdList.apply(idList);
  }

}
