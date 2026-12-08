package cn.addenda.porttrail.server.task;

import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.entity.ServletExecutionRequestEntity;
import cn.addenda.porttrail.server.entity.SignatureCountEntity;
import cn.addenda.porttrail.server.helper.SignatureCountWriter;
import cn.addenda.porttrail.server.mapper.EntryPointEntityMapper;
import cn.addenda.porttrail.server.mapper.EntryPointSnapshotEntityMapper;
import cn.addenda.porttrail.server.mapper.ServletExecutionRequestEntityMapper;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * servlet 请求的保留期清理目标。
 *
 * <p>和通用单表目标的区别：删完之后要按 {@code signature_hash} 把删除行数写回计数缓冲，
 * 否则 {@code t_signature_count.count} 会随着过期清理不断虚高，按 count 清理就永远追不上。
 *
 * @author addenda
 */
public class ServletExecutionRequestCleanupTarget
        extends AbstractSnapshotCleanupTarget<ServletExecutionRequestEntity> {

  private static final String SOURCE = SignatureCountEntity.SERVLET_EXECUTION;

  private final ServletExecutionRequestEntityMapper servletExecutionRequestEntityMapper;

  private final SignatureCountWriter signatureCountWriter;

  public ServletExecutionRequestCleanupTarget(
          PlatformTransactionHelper transactionHelper,
          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
          EntryPointEntityMapper entryPointEntityMapper,
          ServletExecutionRequestEntityMapper servletExecutionRequestEntityMapper,
          SignatureCountWriter signatureCountWriter) {
    super(transactionHelper, entryPointSnapshotEntityMapper, entryPointEntityMapper);
    this.servletExecutionRequestEntityMapper = servletExecutionRequestEntityMapper;
    this.signatureCountWriter = signatureCountWriter;
  }

  @Override
  public String name() {
    return "servlet_execution_request";
  }

  @Override
  public LocalDateTime getRecordTime(ServletExecutionRequestEntity record) {
    return record.getCreateDt();
  }

  @Override
  public List<ServletExecutionRequestEntity> queryOldest(int limit) {
    return servletExecutionRequestEntityMapper.queryOldest(limit);
  }

  @Override
  protected Long getId(ServletExecutionRequestEntity record) {
    return record.getId();
  }

  @Override
  protected Long getSnapshotId(ServletExecutionRequestEntity record) {
    return record.getEntryPointSnapshotId();
  }

  @Override
  protected int physicalDeleteMainByIdList(List<Long> idList) {
    return servletExecutionRequestEntityMapper.physicalDeleteByIdList(idList);
  }

  /**
   * 按签名聚合并递减计数。null 签名（历史数据）不计数。
   */
  @Override
  protected void afterPhysicalDeleteMainByIdList(List<ServletExecutionRequestEntity> recordList) {
    Map<String, Long> deletedCountMap = new HashMap<>();
    for (ServletExecutionRequestEntity record : recordList) {
      if (record.getSignatureHash() == null) {
        continue;
      }
      deletedCountMap.merge(record.getSignatureHash(), 1L, Long::sum);
    }
    deletedCountMap.forEach((signatureHash, count) ->
            signatureCountWriter.addDelta(SOURCE, signatureHash, -count));
  }

}
