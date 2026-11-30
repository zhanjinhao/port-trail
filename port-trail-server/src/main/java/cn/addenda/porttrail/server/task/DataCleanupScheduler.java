package cn.addenda.porttrail.server.task;

import cn.addenda.porttrail.server.config.DataCleanupProperties;
import cn.addenda.porttrail.server.entity.HttpClientExecutionRequestEntity;
import cn.addenda.porttrail.server.entity.HttpClientExecutionResponseEntity;
import cn.addenda.porttrail.server.entity.PreparedStatementExecutionEntity;
import cn.addenda.porttrail.server.entity.RedisExecutionEntity;
import cn.addenda.porttrail.server.entity.ServletExecutionRequestEntity;
import cn.addenda.porttrail.server.entity.ServletExecutionResponseEntity;
import cn.addenda.porttrail.server.entity.StatementExecutionEntity;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;

/**
 * 原始执行数据的定时清理：每类数据只保留最近 {@code retention-hours} 小时内入库的记录。
 *
 * <p><b>不使用 {@code @Scheduled}</b>：cron 由自己读取、自己解析、自己注册到指定的线程池上，
 * 调度器 Bean 是显式注入的 {@link ThreadPoolTaskScheduler}，不依赖 Spring 按类型/名称的隐式选择。
 * <ul>
 *   <li>启动时统一注册（{@link SmartInitializingSingleton}），cron 非法直接启动失败；</li>
 *   <li>cron 为 {@code -} 或未配置的目标不调度；</li>
 *   <li>关闭时取消后续调度（不打断正在执行的批次）。</li>
 * </ul>
 *
 * <p>取数和删除逻辑在 {@link BatchCleanupExecutor} 和 {@link CleanupTarget} 里：
 * 按主键升序取最小的一批，一批里只要出现还在保留期内的记录就停止，只有整批都过期并被删光时才继续下一批。
 * 主键顺序查询，不需要为时间列额外建索引。
 *
 * <p>过期判定统一用入库时间 {@code create_dt}，不是业务上的 start/end：
 * 不受 agent 时钟偏差影响，断线补发的旧数据也按入库时间保留。
 *
 * <p><b>副作用</b>：{@code t_analyze_dedup_result_entity.*_outer_id} 指向执行记录，
 * 执行记录被清掉后这些 id 就查不到原始记录了（去重记录本身保留，它才是长期保存的分析结果）。
 *
 * @author addenda
 */
@Slf4j
@Component
public class DataCleanupScheduler implements SmartInitializingSingleton, DisposableBean {

  private static final String CRON_DISABLED = "-";

  @Autowired
  private ThreadPoolTaskScheduler taskScheduler;

  @Autowired
  private BatchCleanupExecutor batchCleanupExecutor;

  @Autowired
  private DataCleanupProperties cleanupProperties;

  @Autowired
  private CleanupTarget<PreparedStatementExecutionEntity> preparedStatementExecutionCleanupTarget;

  @Autowired
  private CleanupTarget<StatementExecutionEntity> statementExecutionCleanupTarget;

  @Autowired
  private CleanupTarget<HttpClientExecutionRequestEntity> httpClientExecutionRequestCleanupTarget;

  @Autowired
  private CleanupTarget<HttpClientExecutionResponseEntity> httpClientExecutionResponseCleanupTarget;

  @Autowired
  private CleanupTarget<RedisExecutionEntity> redisExecutionCleanupTarget;

  @Autowired
  private CleanupTarget<ServletExecutionRequestEntity> servletExecutionRequestCleanupTarget;

  @Autowired
  private CleanupTarget<ServletExecutionResponseEntity> servletExecutionResponseCleanupTarget;

  private final List<ScheduledFuture<?>> scheduledFutureList = new ArrayList<>();

  @Override
  public void afterSingletonsInstantiated() {
    registerCleanup(preparedStatementExecutionCleanupTarget, this::cleanupPreparedStatementExecution);
    registerCleanup(statementExecutionCleanupTarget, this::cleanupStatementExecution);
    registerCleanup(httpClientExecutionRequestCleanupTarget, this::cleanupHttpClientExecutionRequest);
    registerCleanup(httpClientExecutionResponseCleanupTarget, this::cleanupHttpClientExecutionResponse);
    registerCleanup(redisExecutionCleanupTarget, this::cleanupRedisExecution);
    registerCleanup(servletExecutionRequestCleanupTarget, this::cleanupServletExecutionRequest);
    registerCleanup(servletExecutionResponseCleanupTarget, this::cleanupServletExecutionResponse);
  }

  /**
   * 从配置里取 cron 并注册。cron 非法直接抛异常让启动失败，避免把问题拖到运行期。
   */
  private void registerCleanup(CleanupTarget<?> cleanupTarget, Runnable cleanupJob) {
    String cron = cleanupProperties.getCrons().get(cleanupTarget.name());
    if (!StringUtils.hasText(cron) || CRON_DISABLED.equals(cron.trim())) {
      log.info("cleanup job [{}] is not scheduled, cron: [{}].", cleanupTarget.name(), cron);
      return;
    }
    cron = cron.trim();
    if (!CronExpression.isValidExpression(cron)) {
      throw new IllegalStateException(
              "invalid cron for cleanup job [" + cleanupTarget.name() + "]: " + cron);
    }
    scheduledFutureList.add(taskScheduler.schedule(cleanupJob, new CronTrigger(cron)));
    log.info("cleanup job [{}] scheduled with cron [{}].", cleanupTarget.name(), cron);
  }

  public void cleanupPreparedStatementExecution() {
    runCleanup(preparedStatementExecutionCleanupTarget);
  }

  public void cleanupStatementExecution() {
    runCleanup(statementExecutionCleanupTarget);
  }

  public void cleanupHttpClientExecutionRequest() {
    runCleanup(httpClientExecutionRequestCleanupTarget);
  }

  public void cleanupHttpClientExecutionResponse() {
    runCleanup(httpClientExecutionResponseCleanupTarget);
  }

  public void cleanupRedisExecution() {
    runCleanup(redisExecutionCleanupTarget);
  }

  public void cleanupServletExecutionRequest() {
    runCleanup(servletExecutionRequestCleanupTarget);
  }

  public void cleanupServletExecutionResponse() {
    runCleanup(servletExecutionResponseCleanupTarget);
  }

  private <R> void runCleanup(CleanupTarget<R> cleanupTarget) {
    long retentionHours = cleanupProperties.getRetentionHours();
    if (retentionHours <= 0) {
      log.info("cleanup [{}] is disabled, retention-hours: [{}].", cleanupTarget.name(), retentionHours);
      return;
    }
    try {
      batchCleanupExecutor.execute(cleanupTarget.name(),
              LocalDateTime.now().minusHours(retentionHours),
              cleanupProperties.getBatchSize(), cleanupProperties.getMaxBatches(), cleanupTarget);
    } catch (Throwable t) {
      // 定时任务异常不能抛出去：各批事务已经各自提交/回滚，下一次调度会继续
      log.error("cleanup [{}] failed.", cleanupTarget.name(), t);
    }
  }

  /**
   * 只取消后续调度，不打断正在执行的批次；线程池本身由 {@code ThreadPoolTaskScheduler} 优雅关闭。
   */
  @Override
  public void destroy() {
    for (ScheduledFuture<?> scheduledFuture : scheduledFutureList) {
      scheduledFuture.cancel(false);
    }
    scheduledFutureList.clear();
    log.info("cleanup jobs cancelled.");
  }

}
