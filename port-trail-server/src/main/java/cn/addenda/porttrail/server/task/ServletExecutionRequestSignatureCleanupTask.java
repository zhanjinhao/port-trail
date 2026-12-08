package cn.addenda.porttrail.server.task;

import cn.addenda.porttrail.server.entity.ServletExecutionRequestEntity;
import cn.addenda.porttrail.server.entity.ServletExecutionResponseEntity;
import cn.addenda.porttrail.server.entity.SignatureCountEntity;
import cn.addenda.porttrail.server.mapper.ServletExecutionRequestEntityMapper;
import cn.addenda.porttrail.server.mapper.ServletExecutionResponseEntityMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * servlet 请求按签名保留最近 N 条；删除时同步删响应（按 execution_id）和两边的 entry_point 快照。
 *
 * @author addenda
 */
@Component
public class ServletExecutionRequestSignatureCleanupTask
        extends AbstractSignatureCleanupTask<ServletExecutionRequestEntity> {

  private static final String SOURCE = SignatureCountEntity.SERVLET_EXECUTION;

  @Autowired
  private ServletExecutionRequestEntityMapper servletExecutionRequestEntityMapper;

  @Autowired
  private ServletExecutionResponseEntityMapper servletExecutionResponseEntityMapper;

  @Override
  public String source() {
    return SOURCE;
  }

  @Override
  public long keepCount() {
    return properties.getServletExecution().getKeepCount();
  }

  @Override
  public long cleanupIntervalMs() {
    return properties.getServletExecution().getCleanupIntervalMs();
  }

  @Override
  protected List<ServletExecutionRequestEntity> queryOldestBySignature(String signatureHash, int limit) {
    return servletExecutionRequestEntityMapper.queryOldestBySignature(signatureHash, limit);
  }

  @Override
  protected Long getId(ServletExecutionRequestEntity record) {
    return record.getId();
  }

  @Override
  protected String getExecutionId(ServletExecutionRequestEntity record) {
    return record.getExecutionId();
  }

  @Override
  protected Long getSnapshotId(ServletExecutionRequestEntity record) {
    return record.getEntryPointSnapshotId();
  }

  @Override
  protected int physicalDeleteMainByIdList(List<Long> idList) {
    return servletExecutionRequestEntityMapper.physicalDeleteByIdList(idList);
  }

  @Override
  protected void physicalDeleteChildRows(List<String> executionIdList, List<Long> snapshotIdList) {
    // 查一次拿到 id 和快照 ID；删除按 id 走主键，比按 execution_id 走二级索引少一次回表
    List<ServletExecutionResponseEntity> responseList =
            servletExecutionResponseEntityMapper.queryByExecutionIdList(executionIdList);
    if (CollectionUtils.isEmpty(responseList)) {
      return;
    }
    List<Long> responseIdList = new ArrayList<>(responseList.size());
    for (ServletExecutionResponseEntity response : responseList) {
      responseIdList.add(response.getId());
      if (response.getEntryPointSnapshotId() != null) {
        snapshotIdList.add(response.getEntryPointSnapshotId());
      }
    }
    // 按 id 升序删除，避免并发清理死锁
    Collections.sort(responseIdList);
    servletExecutionResponseEntityMapper.physicalDeleteByIdList(responseIdList);
  }

}
