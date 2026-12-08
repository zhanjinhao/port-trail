package cn.addenda.porttrail.server.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 重复数据签名计数的配置（与具体实现无关的部分）。
 *
 * <p><b>所有标量属性都没有代码默认值，必须在 {@code application.yml} 里配置。</b>
 *
 * <p>{@code write-mode} 不在这里绑定：它由 {@code SignatureCountWriterConfig} 读取，用来选择实现；
 * 缺失或非法都会在启动时失败。
 * Redis 实现自己的配置（{@code redis.flush-interval-ms} 等）声明在 {@code RedisSignatureCountWriter} 上。
 * 超过 {@code keep-count} 的签名由清理任务按 count 删除最老的数据。
 *
 * @author addenda
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "port-trail.task.signature-count")
public class SignatureCountProperties {

  /**
   * 清理时每批处理的签名数 / 每个签名每批删除的行数。
   */
  private int batchSize;

  /**
   * 一次清理最多处理多少批，超出的留给下一轮。
   */
  private int maxBatches;

  private ServletExecution servletExecution = new ServletExecution();

  private RedisExecution redisExecution = new RedisExecution();

  private HttpClientExecution httpClientExecution = new HttpClientExecution();

  /**
   * 每个签名保留的最近条数；小于等于 0 表示不按 count 清理。
   */
  @Getter
  @Setter
  public static class ServletExecution {

    private long keepCount;

    /**
     * 按 count 清理的间隔，单位 ms；小于等于 0 表示不调度（测试用）。
     */
    private long cleanupIntervalMs;
  }

  @Getter
  @Setter
  public static class RedisExecution {

    private long keepCount;

    private long cleanupIntervalMs;
  }

  @Getter
  @Setter
  public static class HttpClientExecution {

    private long keepCount;

    private long cleanupIntervalMs;
  }

}
