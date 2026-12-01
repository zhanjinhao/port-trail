package cn.addenda.porttrail.server.mapper;

import cn.addenda.porttrail.server.entity.HttpClientExecutionResponseEntity;
import org.apache.ibatis.annotations.Param;
import java.util.List;

public interface HttpClientExecutionResponseEntityMapper {
  int insert(HttpClientExecutionResponseEntity httpClientExecutionResponseEntity);
  int updateById(HttpClientExecutionResponseEntity httpClientExecutionResponseEntity);
  int deleteById(@Param("id") Long id);
  int deleteByEntity(HttpClientExecutionResponseEntity httpClientExecutionResponseEntity);
  List<HttpClientExecutionResponseEntity> queryByEntity(HttpClientExecutionResponseEntity httpClientExecutionResponseEntity);
  HttpClientExecutionResponseEntity queryById(@Param("id") Long id);
  List<HttpClientExecutionResponseEntity> queryByIdList(@Param("idList") List<Long> idList);
  Long countByEntity(HttpClientExecutionResponseEntity httpClientExecutionResponseEntity);

  /**
   * 按ID升序查询最小的一批数据，只返回 id、create_dt、entry_point_snapshot_id（清理任务用）
   */
  List<HttpClientExecutionResponseEntity> queryOldest(@Param("limit") int limit);

  /**
   * 按ID集合物理删除数据
   */
  int physicalDeleteByIdList(@Param("idList") List<Long> idList);

  /**
   * 按执行ID集合查询响应（按 count 清理请求时用），只返回 id、entry_point_snapshot_id。
   * <p>
   * 删除按 id 走主键，比按 execution_id 走二级索引少一次回表。
   */
  List<HttpClientExecutionResponseEntity> queryByExecutionIdList(@Param("executionIdList") List<String> executionIdList);
}
