package cn.addenda.porttrail.server.helper;

/**
 * 签名计数的写入接口。
 *
 * <p>两种实现，通过 {@code port-trail.task.signature-count.write-mode} 切换：
 * <ul>
 *   <li>{@code redis}（默认）：{@link #addDelta} 只写 Redis，由实现自己按固定间隔批量落库；</li>
 *   <li>{@code db}：{@link #addDelta} 直接对 MySQL 执行原子自增，没有缓冲。</li>
 * </ul>
 *
 * <p>约定：{@code addDelta} 在数据行的 DB 操作成功之后调用（插入 +1、删除 -n），
 * 实现方失败时只记日志，最坏结果是计数低估（数据多留，不会被多删）。
 *
 * <p>注意：不对外提供「立即落库」的方法。缓冲实现按自己的间隔同步，清理逻辑不要依赖
 * 计数在本次调用里已经落库——最多延误到下一次同步/清理。
 *
 * @author addenda
 */
public interface SignatureCountWriter {

  /**
   * 累加增量（删除时为负）。
   */
  void addDelta(String source, String signatureHash, long delta);

}
