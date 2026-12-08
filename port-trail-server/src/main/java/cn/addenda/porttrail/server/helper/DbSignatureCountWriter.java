package cn.addenda.porttrail.server.helper;

import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.mapper.SignatureCountEntityMapper;
import lombok.extern.slf4j.Slf4j;

/**
 * 签名计数的直写实现（{@code write-mode=db}），由
 * {@link cn.addenda.porttrail.server.config.SignatureCountWriterConfig} 装配。
 * 每次 {@link #addDelta} 直接对 MySQL 执行原子自增。
 *
 * <p>没有 Redis 缓冲，计数几乎实时；代价是数据入库时多一次计数写入。
 * 正增量走 {@code INSERT ... ON DUPLICATE KEY UPDATE}（行不存在要能建出来），
 * 负增量走普通的 {@code UPDATE ... GREATEST(count - n, 0)}（行正常一定存在，
 * 不存在时本来就该保持 0，不需要插入）。
 *
 * <p>事务：每次写都必须由 Spring 管理，不依赖 mybatis-spring 的隐式提交。
 * <ul>
 *   <li>在清理事务里调用时（删除数据递减计数），{@code PROPAGATION_REQUIRED} 加入同一个事务；</li>
 *   <li>在业务线程上调用时（插入数据递增计数），由 {@link PlatformTransactionHelper#doTransaction}
 *       新开一个 Spring 事务并提交。</li>
 * </ul>
 * 失败只记日志（包括提交失败）：最坏结果是计数低估（数据多留，不会被多删）。
 *
 * @author addenda
 */
@Slf4j
public class DbSignatureCountWriter implements SignatureCountWriter {

  private final SignatureCountEntityMapper signatureCountEntityMapper;

  private final PlatformTransactionHelper transactionHelper;

  public DbSignatureCountWriter(SignatureCountEntityMapper signatureCountEntityMapper,
                                PlatformTransactionHelper transactionHelper) {
    this.signatureCountEntityMapper = signatureCountEntityMapper;
    this.transactionHelper = transactionHelper;
    log.info("signature count writer mode: db.");
  }

  @Override
  public void addDelta(String source, String signatureHash, long delta) {
    if (delta == 0) {
      return;
    }
    try {
      if (delta > 0) {
        transactionHelper.doTransaction(() ->
                signatureCountEntityMapper.upsertDelta(source, signatureHash, delta));
      } else {
        // decrement 的入参是递减量，所以取反；行不存在时 no-op，正好等价于 count 已经是 0
        long decrement = -delta;
        transactionHelper.doTransaction(() ->
                signatureCountEntityMapper.decrement(source, signatureHash, decrement));
      }
    } catch (Throwable t) {
      log.error("add signature count delta failed, source: [{}], signatureHash: [{}], delta: [{}].",
              source, signatureHash, delta, t);
    }
  }

}
