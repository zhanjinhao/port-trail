package cn.addenda.porttrail.server.mapper;

import cn.addenda.porttrail.server.entity.PreparedStatementParameterEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * PreparedStatementParameter(PreparedStatementParameterEntity)表数据库访问层
 *
 * @author addenda
 * @since 2026-02-16 19:08:23
 */
public interface PreparedStatementParameterEntityMapper {
  /**
   * 新增数据
   */
  int insert(PreparedStatementParameterEntity preparedStatementParameterEntity);

  /**
   * 按ID更新数据
   */
  int updateById(PreparedStatementParameterEntity preparedStatementParameterEntity);

  /**
   * 按ID删除数据
   */
  int deleteById(@Param("id") Long id);

  /**
   * 按实体类删除数据
   */
  int deleteByEntity(PreparedStatementParameterEntity preparedStatementParameterEntity);

  /**
   * 按实体类查询数据
   */
  List<PreparedStatementParameterEntity> queryByEntity(PreparedStatementParameterEntity preparedStatementParameterEntity);

  /**
   * 按ID查询数据
   */
  PreparedStatementParameterEntity queryById(@Param("id") Long id);

  /**
   * 按ID集合查询数据
   */
  List<PreparedStatementParameterEntity> queryByIdList(@Param("idList") List<Long> idList);

  /**
   * 按实体类计数数据
   */
  Long countByEntity(PreparedStatementParameterEntity preparedStatementParameterEntity);

  /**
   * 按执行ID集合物理删除数据
   */
  int physicalDeleteByExecutionIdList(@Param("executionIdList") List<Long> executionIdList);

}
