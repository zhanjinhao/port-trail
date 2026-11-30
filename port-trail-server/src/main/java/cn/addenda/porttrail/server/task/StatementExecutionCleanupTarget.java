package cn.addenda.porttrail.server.task;

import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.entity.StatementExecutionEntity;
import cn.addenda.porttrail.server.mapper.EntryPointEntityMapper;
import cn.addenda.porttrail.server.mapper.EntryPointSnapshotEntityMapper;
import cn.addenda.porttrail.server.mapper.StatementExecutionEntityMapper;
import cn.addenda.porttrail.server.mapper.StatementSqlEntityMapper;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 清理 {@code t_statement_execution_entity} 及其子表。
 *
 * <p>{@code handleStatementExecution} 每次执行会在同一个事务里写入：
 * 一条执行记录、N 条 {@code t_statement_sql_entity}、一条本次独有的快照和它的
 * {@code t_entry_point_entity}。
 *
 * <p>由 {@code CleanupTargetConfig} 装配。
 *
 * @author addenda
 */
public class StatementExecutionCleanupTarget
        extends AbstractSnapshotCleanupTarget<StatementExecutionEntity> {

  private final StatementExecutionEntityMapper statementExecutionEntityMapper;

  private final StatementSqlEntityMapper statementSqlEntityMapper;

  public StatementExecutionCleanupTarget(
          PlatformTransactionHelper transactionHelper,
          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
          EntryPointEntityMapper entryPointEntityMapper,
          StatementExecutionEntityMapper statementExecutionEntityMapper,
          StatementSqlEntityMapper statementSqlEntityMapper) {
    super(transactionHelper, entryPointSnapshotEntityMapper, entryPointEntityMapper);
    this.statementExecutionEntityMapper = statementExecutionEntityMapper;
    this.statementSqlEntityMapper = statementSqlEntityMapper;
  }

  @Override
  public String name() {
    return "statement_execution";
  }

  @Override
  public LocalDateTime getRecordTime(StatementExecutionEntity record) {
    return record.getCreateDt();
  }

  @Override
  public List<StatementExecutionEntity> queryOldest(int limit) {
    return statementExecutionEntityMapper.queryOldest(limit);
  }

  @Override
  protected Long getId(StatementExecutionEntity record) {
    return record.getId();
  }

  @Override
  protected Long getSnapshotId(StatementExecutionEntity record) {
    return record.getEntryPointSnapshotId();
  }

  @Override
  protected int physicalDeleteMainByIdList(List<Long> idList) {
    statementSqlEntityMapper.physicalDeleteByExecutionIdList(idList);
    return statementExecutionEntityMapper.physicalDeleteByIdList(idList);
  }

}
