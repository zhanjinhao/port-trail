package cn.addenda.porttrail.server.task;

import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.entity.PreparedStatementExecutionEntity;
import cn.addenda.porttrail.server.mapper.EntryPointEntityMapper;
import cn.addenda.porttrail.server.mapper.EntryPointSnapshotEntityMapper;
import cn.addenda.porttrail.server.mapper.PreparedStatementExecutionEntityMapper;
import cn.addenda.porttrail.server.mapper.PreparedStatementParameterEntityMapper;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 清理 {@code t_prepared_statement_execution_entity} 及其子表。
 *
 * <p>{@code handlePreparedStatementExecution} 每次执行会在同一个事务里写入：
 * 一条执行记录、N 条 {@code t_prepared_statement_parameter_entity}、
 * 一条本次独有的快照和它的 {@code t_entry_point_entity}。
 *
 * <p>由 {@code CleanupTargetConfig} 装配。
 *
 * @author addenda
 */
public class PreparedStatementExecutionCleanupTarget
        extends AbstractSnapshotCleanupTarget<PreparedStatementExecutionEntity> {

  private final PreparedStatementExecutionEntityMapper preparedStatementExecutionEntityMapper;

  private final PreparedStatementParameterEntityMapper preparedStatementParameterEntityMapper;

  public PreparedStatementExecutionCleanupTarget(
          PlatformTransactionHelper transactionHelper,
          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
          EntryPointEntityMapper entryPointEntityMapper,
          PreparedStatementExecutionEntityMapper preparedStatementExecutionEntityMapper,
          PreparedStatementParameterEntityMapper preparedStatementParameterEntityMapper) {
    super(transactionHelper, entryPointSnapshotEntityMapper, entryPointEntityMapper);
    this.preparedStatementExecutionEntityMapper = preparedStatementExecutionEntityMapper;
    this.preparedStatementParameterEntityMapper = preparedStatementParameterEntityMapper;
  }

  @Override
  public String name() {
    return "prepared_statement_execution";
  }

  /**
   * 按入库时间判定，不受 agent 时钟偏差影响；agent 断线补发的执行也按入库时间保留。
   */
  @Override
  public LocalDateTime getRecordTime(PreparedStatementExecutionEntity record) {
    return record.getCreateDt();
  }

  @Override
  public List<PreparedStatementExecutionEntity> queryOldest(int limit) {
    return preparedStatementExecutionEntityMapper.queryOldest(limit);
  }

  @Override
  protected Long getId(PreparedStatementExecutionEntity record) {
    return record.getId();
  }

  @Override
  protected Long getSnapshotId(PreparedStatementExecutionEntity record) {
    return record.getEntryPointSnapshotId();
  }

  @Override
  protected int physicalDeleteMainByIdList(List<Long> idList) {
    preparedStatementParameterEntityMapper.physicalDeleteByExecutionIdList(idList);
    return preparedStatementExecutionEntityMapper.physicalDeleteByIdList(idList);
  }

}
