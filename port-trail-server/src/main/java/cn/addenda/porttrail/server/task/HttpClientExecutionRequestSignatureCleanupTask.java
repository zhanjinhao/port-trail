package cn.addenda.porttrail.server.task;

import cn.addenda.porttrail.server.entity.HttpClientExecutionRequestEntity;
import cn.addenda.porttrail.server.entity.HttpClientExecutionResponseEntity;
import cn.addenda.porttrail.server.entity.SignatureCountEntity;
import cn.addenda.porttrail.server.mapper.HttpClientExecutionRequestEntityMapper;
import cn.addenda.porttrail.server.mapper.HttpClientExecutionResponseEntityMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * http client 请求按签名保留最近 N 条；删除时同步删响应（按 execution_id）和两边的 entry_point 快照。
 *
 * @author addenda
 */
@Component
public class HttpClientExecutionRequestSignatureCleanupTask
        extends AbstractSignatureCleanupTask<HttpClientExecutionRequestEntity> {

  private static final String SOURCE = SignatureCountEntity.HTTP_CLIENT_EXECUTION;

  @Autowired
  private HttpClientExecutionRequestEntityMapper httpClientExecutionRequestEntityMapper;

  @Autowired
  private HttpClientExecutionResponseEntityMapper httpClientExecutionResponseEntityMapper;

  @Override
  public String source() {
    return SOURCE;
  }

  @Override
  public long keepCount() {
    return properties.getHttpClientExecution().getKeepCount();
  }

  @Override
  public long cleanupIntervalMs() {
    return properties.getHttpClientExecution().getCleanupIntervalMs();
  }

  @Override
  protected List<HttpClientExecutionRequestEntity> queryOldestBySignature(String signatureHash, int limit) {
    return httpClientExecutionRequestEntityMapper.queryOldestBySignature(signatureHash, limit);
  }

  @Override
  protected Long getId(HttpClientExecutionRequestEntity record) {
    return record.getId();
  }

  @Override
  protected String getExecutionId(HttpClientExecutionRequestEntity record) {
    return record.getExecutionId();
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
  protected void physicalDeleteChildRows(List<String> executionIdList, List<Long> snapshotIdList) {
    // 查一次拿到 id 和快照 ID；删除按 id 走主键，比按 execution_id 走二级索引少一次回表
    List<HttpClientExecutionResponseEntity> responseList =
            httpClientExecutionResponseEntityMapper.queryByExecutionIdList(executionIdList);
    if (CollectionUtils.isEmpty(responseList)) {
      return;
    }
    List<Long> responseIdList = new ArrayList<>(responseList.size());
    for (HttpClientExecutionResponseEntity response : responseList) {
      responseIdList.add(response.getId());
      if (response.getEntryPointSnapshotId() != null) {
        snapshotIdList.add(response.getEntryPointSnapshotId());
      }
    }
    // 按 id 升序删除，避免并发清理死锁
    Collections.sort(responseIdList);
    httpClientExecutionResponseEntityMapper.physicalDeleteByIdList(responseIdList);
  }

}
