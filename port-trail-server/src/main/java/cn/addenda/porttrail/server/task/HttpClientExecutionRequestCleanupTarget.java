package cn.addenda.porttrail.server.task;

import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.entity.HttpClientExecutionRequestEntity;
import cn.addenda.porttrail.server.entity.SignatureCountEntity;
import cn.addenda.porttrail.server.helper.SignatureCountWriter;
import cn.addenda.porttrail.server.mapper.EntryPointEntityMapper;
import cn.addenda.porttrail.server.mapper.EntryPointSnapshotEntityMapper;
import cn.addenda.porttrail.server.mapper.HttpClientExecutionRequestEntityMapper;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * http client 请求的保留期清理目标：删完之后按签名递减计数。
 *
 * <p>响应有独立的保留期清理任务，这里只删请求。
 *
 * @author addenda
 */
public class HttpClientExecutionRequestCleanupTarget
        extends AbstractSnapshotCleanupTarget<HttpClientExecutionRequestEntity> {

  private static final String SOURCE = SignatureCountEntity.HTTP_CLIENT_EXECUTION;

  private final HttpClientExecutionRequestEntityMapper httpClientExecutionRequestEntityMapper;

  private final SignatureCountWriter signatureCountWriter;

  public HttpClientExecutionRequestCleanupTarget(
          PlatformTransactionHelper transactionHelper,
          EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper,
          EntryPointEntityMapper entryPointEntityMapper,
          HttpClientExecutionRequestEntityMapper httpClientExecutionRequestEntityMapper,
          SignatureCountWriter signatureCountWriter) {
    super(transactionHelper, entryPointSnapshotEntityMapper, entryPointEntityMapper);
    this.httpClientExecutionRequestEntityMapper = httpClientExecutionRequestEntityMapper;
    this.signatureCountWriter = signatureCountWriter;
  }

  @Override
  public String name() {
    return "http_client_execution_request";
  }

  @Override
  public LocalDateTime getRecordTime(HttpClientExecutionRequestEntity record) {
    return record.getCreateDt();
  }

  @Override
  public List<HttpClientExecutionRequestEntity> queryOldest(int limit) {
    return httpClientExecutionRequestEntityMapper.queryOldest(limit);
  }

  @Override
  protected Long getId(HttpClientExecutionRequestEntity record) {
    return record.getId();
  }

  @Override
  protected Long getSnapshotId(HttpClientExecutionRequestEntity record) {
    return record.getEntryPointSnapshotId();
  }

  @Override
  protected int physicalDeleteMainByIdList(List<Long> idList) {
    return httpClientExecutionRequestEntityMapper.physicalDeleteByIdList(idList);
  }

  @Override
  protected void afterPhysicalDeleteMainByIdList(List<HttpClientExecutionRequestEntity> recordList) {
    Map<String, Long> deletedCountMap = new HashMap<>();
    for (HttpClientExecutionRequestEntity record : recordList) {
      if (record.getSignatureHash() == null) {
        continue;
      }
      deletedCountMap.merge(record.getSignatureHash(), 1L, Long::sum);
    }
    deletedCountMap.forEach((signatureHash, count) ->
            signatureCountWriter.addDelta(SOURCE, signatureHash, -count));
  }

}
