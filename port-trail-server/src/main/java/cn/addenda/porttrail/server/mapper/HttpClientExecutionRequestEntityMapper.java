package cn.addenda.porttrail.server.mapper;

import cn.addenda.porttrail.server.entity.HttpClientExecutionRequestEntity;
import org.apache.ibatis.annotations.Param;
import java.util.List;

public interface HttpClientExecutionRequestEntityMapper {
  int insert(HttpClientExecutionRequestEntity httpClientExecutionRequestEntity);
  int updateById(HttpClientExecutionRequestEntity httpClientExecutionRequestEntity);
  int deleteById(@Param("id") Long id);
  int deleteByEntity(HttpClientExecutionRequestEntity httpClientExecutionRequestEntity);
  List<HttpClientExecutionRequestEntity> queryByEntity(HttpClientExecutionRequestEntity httpClientExecutionRequestEntity);
  HttpClientExecutionRequestEntity queryById(@Param("id") Long id);
  List<HttpClientExecutionRequestEntity> queryByIdList(@Param("idList") List<Long> idList);
  Long countByEntity(HttpClientExecutionRequestEntity httpClientExecutionRequestEntity);

  /**
   * 按ID升序查询最小的一批数据，只返回 id、create_dt、entry_point_snapshot_id（清理任务用）
   */
  List<HttpClientExecutionRequestEntity> queryOldest(@Param("limit") int limit);

  /**
   * 按ID集合物理删除数据
   */
  int physicalDeleteByIdList(@Param("idList") List<Long> idList);
}
