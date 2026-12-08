package cn.addenda.porttrail.server.task;

import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.entity.RedisExecutionEntity;
import cn.addenda.porttrail.server.entity.SignatureCountEntity;
import cn.addenda.porttrail.server.helper.SignatureCountWriter;
import cn.addenda.porttrail.server.mapper.EntryPointEntityMapper;
import cn.addenda.porttrail.server.mapper.EntryPointSnapshotEntityMapper;
import cn.addenda.porttrail.server.mapper.RedisExecutionEntityMapper;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * redis 执行的保留期清理目标：删完之后按签名递减计数。
 *
 * @author addenda
 */
public class RedisExecutionCleanupTarget extends AbstractSnapshotCleanupTarget<RedisExecutionEntity> {

  private static final String SOURCE = SignatureCountEntity.REDIS_EXECUTION;

  private final RedisExecutionEntityMapper redisExecutionEntityMapper;

  private final SignatureCountWriter signatureCountWriter;

  public RedisExecutionCleanupTarget(
          PlatformTransactionHelper transactionHelper,
          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
          EntryPointEntityMapper entryPointEntityMapper,
          RedisExecutionEntityMapper redisExecutionEntityMapper,
          SignatureCountWriter signatureCountWriter) {
    super(transactionHelper, entryPointSnapshotEntityMapper, entryPointEntityMapper);
    this.redisExecutionEntityMapper = redisExecutionEntityMapper;
    this.signatureCountWriter = signatureCountWriter;
  }

  @Override
  public String name() {
    return "redis_execution";
  }

  @Override
  public LocalDateTime getRecordTime(RedisExecutionEntity record) {
    return record.getCreateDt();
  }

  @Override
  public List<RedisExecutionEntity> queryOldest(int limit) {
    return redisExecutionEntityMapper.queryOldest(limit);
  }

  @Override
  protected Long getId(RedisExecutionEntity record) {
    return record.getId();
  }

  @Override
  protected Long getSnapshotId(RedisExecutionEntity record) {
    return record.getEntryPointSnapshotId();
  }

  @Override
  protected int physicalDeleteMainByIdList(List<Long> idList) {
    return redisExecutionEntityMapper.physicalDeleteByIdList(idList);
  }

  @Override
  protected void afterPhysicalDeleteMainByIdList(List<RedisExecutionEntity> recordList) {
    Map<String, Long> deletedCountMap = new HashMap<>();
    for (RedisExecutionEntity record : recordList) {
      if (record.getSignatureHash() == null) {
        continue;
      }
      deletedCountMap.merge(record.getSignatureHash(), 1L, Long::sum);
    }
    deletedCountMap.forEach((signatureHash, count) ->
            signatureCountWriter.addDelta(SOURCE, signatureHash, -count));
  }

}
