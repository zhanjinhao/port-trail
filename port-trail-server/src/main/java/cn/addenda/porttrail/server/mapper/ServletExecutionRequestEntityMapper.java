package cn.addenda.porttrail.server.mapper;

import cn.addenda.porttrail.server.entity.ServletExecutionRequestEntity;
import org.apache.ibatis.annotations.Param;
import java.util.List;

public interface ServletExecutionRequestEntityMapper {
  int insert(ServletExecutionRequestEntity servletExecutionRequestEntity);
  int updateById(ServletExecutionRequestEntity servletExecutionRequestEntity);
  int deleteById(@Param("id") Long id);
  int deleteByEntity(ServletExecutionRequestEntity servletExecutionRequestEntity);
  List<ServletExecutionRequestEntity> queryByEntity(ServletExecutionRequestEntity servletExecutionRequestEntity);
  ServletExecutionRequestEntity queryById(@Param("id") Long id);
  List<ServletExecutionRequestEntity> queryByIdList(@Param("idList") List<Long> idList);
  Long countByEntity(ServletExecutionRequestEntity servletExecutionRequestEntity);

  /**
   * 按ID升序查询最小的一批数据，只返回 id、create_dt、entry_point_snapshot_id（清理任务用）
   */
  List<ServletExecutionRequestEntity> queryOldest(@Param("limit") int limit);

  /**
   * 按ID集合物理删除数据
   */
  int physicalDeleteByIdList(@Param("idList") List<Long> idList);

  /**
   * 按签名哈希取最老的一批（按 count 清理用），只返回 id、execution_id、entry_point_snapshot_id
   */
  List<ServletExecutionRequestEntity> queryOldestBySignature(@Param("signatureHash") String signatureHash,
                                                             @Param("limit") int limit);
}
