package cn.addenda.porttrail.server.mapper;

import cn.addenda.porttrail.server.entity.SignatureCountEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 重复数据签名计数(SignatureCountEntity)表数据库访问层。
 *
 * <p>只提供计数场景需要的原子操作，不做通用的增删改查。
 *
 * @author addenda
 */
public interface SignatureCountEntityMapper {

  /**
   * 累加一个增量（delta 可以为负）：行不存在则插入，存在则原子累加。
   * 结果不为负，避免计数被减成负数。
   */
  int upsertDelta(@Param("source") String source,
                  @Param("signatureHash") String signatureHash,
                  @Param("delta") long delta);

  /**
   * 查询计数超过阈值的签名，按 count 倒序。
   */
  List<SignatureCountEntity> queryExceeded(@Param("source") String source,
                                           @Param("keepCount") long keepCount,
                                           @Param("limit") int limit);

  /**
   * 原子递减，结果不为负。
   */
  int decrement(@Param("source") String source,
                @Param("signatureHash") String signatureHash,
                @Param("delta") long delta);

  /**
   * 按 source + signatureHash 查询，主要给测试和排查用。
   */
  SignatureCountEntity queryBySourceAndSignature(@Param("source") String source,
                                                 @Param("signatureHash") String signatureHash);

}
