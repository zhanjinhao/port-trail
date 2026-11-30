package cn.addenda.porttrail.server.task;

import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.entity.HttpClientExecutionRequestEntity;
import cn.addenda.porttrail.server.entity.HttpClientExecutionResponseEntity;
import cn.addenda.porttrail.server.entity.PreparedStatementExecutionEntity;
import cn.addenda.porttrail.server.entity.RedisExecutionEntity;
import cn.addenda.porttrail.server.entity.ServletExecutionRequestEntity;
import cn.addenda.porttrail.server.entity.ServletExecutionResponseEntity;
import cn.addenda.porttrail.server.entity.StatementExecutionEntity;
import cn.addenda.porttrail.server.mapper.EntryPointEntityMapper;
import cn.addenda.porttrail.server.mapper.EntryPointSnapshotEntityMapper;
import cn.addenda.porttrail.server.mapper.HttpClientExecutionRequestEntityMapper;
import cn.addenda.porttrail.server.mapper.HttpClientExecutionResponseEntityMapper;
import cn.addenda.porttrail.server.mapper.PreparedStatementExecutionEntityMapper;
import cn.addenda.porttrail.server.mapper.PreparedStatementParameterEntityMapper;
import cn.addenda.porttrail.server.mapper.RedisExecutionEntityMapper;
import cn.addenda.porttrail.server.mapper.ServletExecutionRequestEntityMapper;
import cn.addenda.porttrail.server.mapper.ServletExecutionResponseEntityMapper;
import cn.addenda.porttrail.server.mapper.StatementExecutionEntityMapper;
import cn.addenda.porttrail.server.mapper.StatementSqlEntityMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 所有清理目标的装配入口：7 个 {@link CleanupTarget} Bean 都定义在这里。
 *
 * <p>target 本身是无状态对象、只被 {@code DataCleanupScheduler} 使用，所以不做组件扫描，
 * 依赖全部由这里显式传入。
 *
 * @author addenda
 */
@Configuration
public class CleanupTargetConfig {

  @Bean
  public CleanupTarget<PreparedStatementExecutionEntity> preparedStatementExecutionCleanupTarget(
          PlatformTransactionHelper transactionHelper,
          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
          EntryPointEntityMapper entryPointEntityMapper,
          PreparedStatementExecutionEntityMapper preparedStatementExecutionEntityMapper,
          PreparedStatementParameterEntityMapper preparedStatementParameterEntityMapper) {
    return new PreparedStatementExecutionCleanupTarget(transactionHelper,
            entryPointSnapshotEntityMapper, entryPointEntityMapper,
            preparedStatementExecutionEntityMapper, preparedStatementParameterEntityMapper);
  }

  @Bean
  public CleanupTarget<StatementExecutionEntity> statementExecutionCleanupTarget(
          PlatformTransactionHelper transactionHelper,
          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
          EntryPointEntityMapper entryPointEntityMapper,
          StatementExecutionEntityMapper statementExecutionEntityMapper,
          StatementSqlEntityMapper statementSqlEntityMapper) {
    return new StatementExecutionCleanupTarget(transactionHelper,
            entryPointSnapshotEntityMapper, entryPointEntityMapper,
            statementExecutionEntityMapper, statementSqlEntityMapper);
  }

  @Bean
  public CleanupTarget<HttpClientExecutionRequestEntity> httpClientExecutionRequestCleanupTarget(
          PlatformTransactionHelper transactionHelper,
          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
          EntryPointEntityMapper entryPointEntityMapper,
          HttpClientExecutionRequestEntityMapper mapper) {
    return new SingleTableSnapshotCleanupTarget<>("http_client_execution_request",
            mapper::queryOldest, mapper::physicalDeleteByIdList,
            HttpClientExecutionRequestEntity::getId,
            HttpClientExecutionRequestEntity::getEntryPointSnapshotId,
            HttpClientExecutionRequestEntity::getCreateDt,
            transactionHelper, entryPointSnapshotEntityMapper, entryPointEntityMapper);
  }

  @Bean
  public CleanupTarget<HttpClientExecutionResponseEntity> httpClientExecutionResponseCleanupTarget(
          PlatformTransactionHelper transactionHelper,
          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
          EntryPointEntityMapper entryPointEntityMapper,
          HttpClientExecutionResponseEntityMapper mapper) {
    return new SingleTableSnapshotCleanupTarget<>("http_client_execution_response",
            mapper::queryOldest, mapper::physicalDeleteByIdList,
            HttpClientExecutionResponseEntity::getId,
            HttpClientExecutionResponseEntity::getEntryPointSnapshotId,
            HttpClientExecutionResponseEntity::getCreateDt,
            transactionHelper, entryPointSnapshotEntityMapper, entryPointEntityMapper);
  }

  @Bean
  public CleanupTarget<RedisExecutionEntity> redisExecutionCleanupTarget(
          PlatformTransactionHelper transactionHelper,
          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
          EntryPointEntityMapper entryPointEntityMapper,
          RedisExecutionEntityMapper mapper) {
    return new SingleTableSnapshotCleanupTarget<>("redis_execution",
            mapper::queryOldest, mapper::physicalDeleteByIdList,
            RedisExecutionEntity::getId,
            RedisExecutionEntity::getEntryPointSnapshotId,
            RedisExecutionEntity::getCreateDt,
            transactionHelper, entryPointSnapshotEntityMapper, entryPointEntityMapper);
  }

  @Bean
  public CleanupTarget<ServletExecutionRequestEntity> servletExecutionRequestCleanupTarget(
          PlatformTransactionHelper transactionHelper,
          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
          EntryPointEntityMapper entryPointEntityMapper,
          ServletExecutionRequestEntityMapper mapper) {
    return new SingleTableSnapshotCleanupTarget<>("servlet_execution_request",
            mapper::queryOldest, mapper::physicalDeleteByIdList,
            ServletExecutionRequestEntity::getId,
            ServletExecutionRequestEntity::getEntryPointSnapshotId,
            ServletExecutionRequestEntity::getCreateDt,
            transactionHelper, entryPointSnapshotEntityMapper, entryPointEntityMapper);
  }

  @Bean
  public CleanupTarget<ServletExecutionResponseEntity> servletExecutionResponseCleanupTarget(
          PlatformTransactionHelper transactionHelper,
          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
          EntryPointEntityMapper entryPointEntityMapper,
          ServletExecutionResponseEntityMapper mapper) {
    return new SingleTableSnapshotCleanupTarget<>("servlet_execution_response",
            mapper::queryOldest, mapper::physicalDeleteByIdList,
            ServletExecutionResponseEntity::getId,
            ServletExecutionResponseEntity::getEntryPointSnapshotId,
            ServletExecutionResponseEntity::getCreateDt,
            transactionHelper, entryPointSnapshotEntityMapper, entryPointEntityMapper);
  }

}
