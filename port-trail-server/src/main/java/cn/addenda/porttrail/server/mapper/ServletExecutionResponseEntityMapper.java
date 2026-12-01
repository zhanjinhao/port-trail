package cn.addenda.porttrail.server.mapper;

import cn.addenda.porttrail.server.entity.ServletExecutionResponseEntity;
import org.apache.ibatis.annotations.Param;
import java.util.List;

public interface ServletExecutionResponseEntityMapper {
  int insert(ServletExecutionResponseEntity servletExecutionResponseEntity);
  int updateById(ServletExecutionResponseEntity servletExecutionResponseEntity);
  int deleteById(@Param("id") Long id);
  int deleteByEntity(ServletExecutionResponseEntity servletExecutionResponseEntity);
  List<ServletExecutionResponseEntity> queryByEntity(ServletExecutionResponseEntity servletExecutionResponseEntity);
  ServletExecutionResponseEntity queryById(@Param("id") Long id);
  List<ServletExecutionResponseEntity> queryByIdList(@Param("idList") List<Long> idList);
  Long countByEntity(ServletExecutionResponseEntity servletExecutionResponseEntity);

  /**
   * 按ID升序查询最小的一批数据，只返回 id、create_dt、entry_point_snapshot_id（清理任务用）
   */
  List<ServletExecutionResponseEntity> queryOldest(@Param("limit") int limit);

  /**
   * 按ID集合物理删除数据
   */
  int physicalDeleteByIdList(@Param("idList") List<Long> idList);

  /**
   * 按执行ID集合查询响应（按 count 清理请求时用），只返回 id、entry_point_snapshot_id。
   * <p>
   * 删除按 id 走主键，比按 execution_id 走二级索引少一次回表。
   */
  List<ServletExecutionResponseEntity> queryByExecutionIdList(@Param("executionIdList") List<String> executionIdList);
}
