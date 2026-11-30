package cn.addenda.porttrail.server.mapper;

import cn.addenda.porttrail.server.entity.PreparedStatementExecutionEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * PreparedStatementExecution(PreparedStatementExecutionEntity)表数据库访问层
 *
 * @author addenda
 * @since 2026-02-16 19:07:53
 */
public interface PreparedStatementExecutionEntityMapper {
  /**
   * 新增数据
   */
  int insert(PreparedStatementExecutionEntity preparedStatementExecutionEntity);

  /**
   * 按ID更新数据
   */
  int updateById(PreparedStatementExecutionEntity preparedStatementExecutionEntity);

  /**
   * 按ID删除数据
   */
  int deleteById(@Param("id") Long id);

  /**
   * 按实体类删除数据
   */
  int deleteByEntity(PreparedStatementExecutionEntity preparedStatementExecutionEntity);

  /**
   * 按实体类查询数据
   */
  List<PreparedStatementExecutionEntity> queryByEntity(PreparedStatementExecutionEntity preparedStatementExecutionEntity);

  /**
   * 按ID查询数据
   */
  PreparedStatementExecutionEntity queryById(@Param("id") Long id);

  /**
   * 按ID集合查询数据
   */
  List<PreparedStatementExecutionEntity> queryByIdList(@Param("idList") List<Long> idList);

  /**
   * 按实体类计数数据
   */
  Long countByEntity(PreparedStatementExecutionEntity preparedStatementExecutionEntity);

  /**
   * 按 ID 升序查询最小的一批执行记录，只返回 {@code id}、{@code create_dt}、
   * {@code entry_point_snapshot_id}（给清理任务用，避免把 TEXT 列读出来）
   * <p>
   * 不做时间过滤、走主键索引，过期判定交给调用方；不按 {@code delete_flag} 过滤，
   * 因为清理是物理删除，逻辑删除的行同样要回收
   */
  List<PreparedStatementExecutionEntity> queryOldest(@Param("limit") int limit);

  /**
   * 按ID集合物理删除数据
   */
  int physicalDeleteByIdList(@Param("idList") List<Long> idList);

}
