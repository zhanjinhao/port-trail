package cn.addenda.porttrail.server.task;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 分批清理的执行器。循环逻辑只写一次，清理哪张表由 {@link CleanupTarget} 决定。
 *
 * <p><b>取数方式</b>：按 ID 升序取最小的一批（不做时间过滤）。这样：
 * <ul>
 *   <li>直接走主键索引，<b>不需要为时间列额外建索引</b>；</li>
 *   <li>每批只取少量列，按批处理，不会出现一次性大查询。</li>
 * </ul>
 *
 * <p><b>停止条件</b>：一批里只要出现<b>还在保留期内</b>的记录，就说明已经到边界，直接停止——
 * 按 ID 升序说明后面的只会更新。只有<b>整批都过期并被删光</b>时才继续看下一批。
 * 所以正常情况下只查一次；整批全删光才可能多查几次。
 *
 * <p>这个判断依赖「ID 升序 ≈ 入库时间升序」。
 *
 * <p>已有数据删除完之后，每次调度最多取一批未过期的数据就退出，成本很低。
 *
 * @author addenda
 */
@Slf4j
@Component
public class BatchCleanupExecutor {

  /**
   * @param name       目标名称，仅用于日志
   * @param expireAt   到期时刻，记录时间早于它的视为过期
   * @param batchSize  每批条数
   * @param maxBatches 单次最多处理多少批，超出的留给下次调度
   * @return 删除的主记录数
   */
  public <R> int execute(String name, LocalDateTime expireAt,
                         int batchSize, int maxBatches, CleanupTarget<R> target) {
    int totalDeleted = 0;
    int batchIndex = 0;

    for (; batchIndex < maxBatches; batchIndex++) {
      List<R> batch = target.queryOldest(batchSize);
      if (CollectionUtils.isEmpty(batch)) {
        break;
      }

      List<R> expiredList = new ArrayList<>(batch.size());
      for (R record : batch) {
        LocalDateTime recordTime = target.getRecordTime(record);
        // 拿不到时间就按已过期处理，避免这类数据永远留着
        if (recordTime == null || recordTime.isBefore(expireAt)) {
          expiredList.add(record);
        }
      }
      if (expiredList.isEmpty()) {
        // 最小的一批都还在保留期内，后面的只会更新，直接停止
        break;
      }

      int deleted = target.physicalDeleteBatch(expiredList);
      totalDeleted += deleted;
      log.info("cleanup [{}], batch: [{}], selected: [{}], expired: [{}], deleted: [{}].",
              name, batchIndex, batch.size(), expiredList.size(), deleted);

      // 批里还有没被删的记录（在保留期内）→ 边界已到，后面的只会更新
      if (expiredList.size() < batch.size()) {
        break;
      }
      // 整批都删光了，但不满一批说明已经取到表尾
      if (batch.size() < batchSize) {
        break;
      }
    }

    if (batchIndex >= maxBatches) {
      log.warn("cleanup [{}] reached max-batches: [{}], remaining data will be cleaned by the next run.",
              name, maxBatches);
    }
    log.info("cleanup [{}] finished, expireAt: [{}], deleted: [{}].", name, expireAt, totalDeleted);
    return totalDeleted;
  }

}
