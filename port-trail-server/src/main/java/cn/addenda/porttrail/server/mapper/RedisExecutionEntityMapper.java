package cn.addenda.porttrail.server.mapper;

import org.apache.ibatis.annotations.Param;

import java.util.List;

import cn.addenda.porttrail.server.entity.RedisExecutionEntity;

/**
 * RedisExecution(RedisExecutionEntity)表数据库访问层
 *
 * @author addenda
 * @since 2026-06-23 22:13:26
 */
public interface RedisExecutionEntityMapper {
  /**
   * 新增数据
   */
  int insert(RedisExecutionEntity redisExecutionEntity);

  /**
   * 按ID更新数据
   */
  int updateById(RedisExecutionEntity redisExecutionEntity);

  /**
   * 按ID删除数据
   */
  int deleteById(@Param("id") Long id);

  /**
   * 按实体类删除数据
   */
  int deleteByEntity(RedisExecutionEntity redisExecutionEntity);

  /**
   * 按实体类查询数据
   */
  List<RedisExecutionEntity> queryByEntity(RedisExecutionEntity redisExecutionEntity);

  /**
   * 按ID查询数据
   */
  RedisExecutionEntity queryById(@Param("id") Long id);

  /**
   * 按ID集合查询数据
   */
  List<RedisExecutionEntity> queryByIdList(@Param("idList") List<Long> idList);

  /**
   * 按实体类计数数据
   */
  Long countByEntity(RedisExecutionEntity redisExecutionEntity);

  /**
   * 按ID升序查询最小的一批数据，只返回 id、create_dt、entry_point_snapshot_id（清理任务用）
   */
  List<RedisExecutionEntity> queryOldest(@Param("limit") int limit);

  /**
   * 按ID集合物理删除数据
   */
  int physicalDeleteByIdList(@Param("idList") List<Long> idList);

  /**
   * 按签名哈希取最老的一批（按 count 清理用），只返回 id、entry_point_snapshot_id
   */
  List<RedisExecutionEntity> queryOldestBySignature(@Param("signatureHash") String signatureHash,
                                                    @Param("limit") int limit);

}

