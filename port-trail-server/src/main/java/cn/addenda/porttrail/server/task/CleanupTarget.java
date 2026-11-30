package cn.addenda.porttrail.server.task;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 一个可被 {@link BatchCleanupExecutor} 清理的数据目标。
 *
 * <p>实现类只负责「取最小的一批」「判断时间」「删除」，过期判定和分批循环由执行器统一处理，
 * 新增其它数据的清理时只需要再实现一个 target。
 *
 * @param <R> 单条记录的类型
 * @author addenda
 */
public interface CleanupTarget<R> {

  /**
   * 目标名称，用于日志。
   */
  String name();

  /**
   * 按 ID 升序查询最小的一批数据，不做过期过滤；走主键索引，不需要为时间列额外建索引。
   *
   * <p>只查删除需要的列，避免把 TEXT 等大字段读出来。
   */
  List<R> queryOldest(int limit);

  /**
   * 记录的业务时间，用于判断是否过期。返回 null 时按已过期处理（避免这类数据永远留下）。
   */
  LocalDateTime getRecordTime(R record);

  /**
   * 物理删除给定记录（含子表数据），在实现类自己的事务里执行。
   *
   * @return 删除的主记录数
   */
  int physicalDeleteBatch(List<R> recordList);

}
