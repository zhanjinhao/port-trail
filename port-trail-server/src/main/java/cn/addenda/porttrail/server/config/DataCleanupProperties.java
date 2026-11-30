package cn.addenda.porttrail.server.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 原始数据（各类 execution、参数、entry_point 快照）的定时清理配置。
 *
 * @author addenda
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "port-trail.task.cleanup")
public class DataCleanupProperties {

  /**
   * 保留时长，单位小时，默认 24；小于等于 0 表示关闭所有清理。
   */
  private long retentionHours = 24;

  /**
   * 每批处理的条数，默认 1000。每批一个独立事务，避免长事务和一次性大范围加锁。
   */
  private int batchSize = 1000;

  /**
   * 单个类型单次最多处理多少批，默认 100（约 10 万条）。超出的部分留给下一次调度。
   */
  private int maxBatches = 100;

  /**
   * 各清理目标的 cron。key 是 {@code CleanupTarget#name()}；值为 {@code -} 或不配置表示不调度。
   */
  private Map<String, String> crons = new LinkedHashMap<>();

}
