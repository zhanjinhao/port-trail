package cn.addenda.porttrail.server.task;

import cn.addenda.porttrail.server.entity.RedisExecutionEntity;
import cn.addenda.porttrail.server.entity.SignatureCountEntity;
import cn.addenda.porttrail.server.mapper.RedisExecutionEntityMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * redis 执行记录按签名保留最近 N 条；删除时同步删 entry_point 快照。
 *
 * @author addenda
 */
@Component
public class RedisExecutionSignatureCleanupTask extends AbstractSignatureCleanupTask<RedisExecutionEntity> {

  private static final String SOURCE = SignatureCountEntity.REDIS_EXECUTION;

  @Autowired
  private RedisExecutionEntityMapper redisExecutionEntityMapper;

  @Override
  public String source() {
    return SOURCE;
  }

  @Override
  public long keepCount() {
    return properties.getRedisExecution().getKeepCount();
  }

  @Override
  public long cleanupIntervalMs() {
    return properties.getRedisExecution().getCleanupIntervalMs();
  }

  @Override
  protected List<RedisExecutionEntity> queryOldestBySignature(String signatureHash, int limit) {
    return redisExecutionEntityMapper.queryOldestBySignature(signatureHash, limit);
  }

  @Override
  protected Long getId(RedisExecutionEntity record) {
    return record.getId();
  }

  @Override
  protected String getExecutionId(RedisExecutionEntity record) {
    // redis 执行没有响应子表
    return null;
  }

  @Override
  protected Long getSnapshotId(RedisExecutionEntity record) {
    return record.getEntryPointSnapshotId();
  }

  @Override
  protected int physicalDeleteMainByIdList(List<Long> idList) {
    return redisExecutionEntityMapper.physicalDeleteByIdList(idList);
  }

}
