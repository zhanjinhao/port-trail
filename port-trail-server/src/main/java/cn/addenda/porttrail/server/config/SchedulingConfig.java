package cn.addenda.porttrail.server.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * 定时任务的线程池。
 *
 * <p>项目里不用 {@code @Scheduled}，{@link cn.addenda.porttrail.server.task.DataCleanupScheduler}
 * 显式注入这个 Bean，并用 {@code CronTrigger} 自己注册任务。这个 Bean 同时也让 Spring Boot 的
 * {@code TaskSchedulingAutoConfiguration}（{@code @ConditionalOnMissingBean(TaskScheduler.class)}）
 * 不再创建默认的单线程调度器。注意：{@code spring.task.scheduling.*} 不生效，
 * 用 {@code port-trail.task.scheduler.*}。
 *
 * <p>关闭应用时等待正在执行的批次结束，避免事务做到一半被中断。
 *
 * @author addenda
 */
@Slf4j
@Configuration
public class SchedulingConfig {

  @Bean
  public ThreadPoolTaskScheduler taskScheduler(
          @Value("${port-trail.task.scheduler.pool-size:4}") int poolSize,
          @Value("${port-trail.task.scheduler.thread-name-prefix:port-trail-task-}") String threadNamePrefix,
          @Value("${port-trail.task.scheduler.await-termination-seconds:60}") int awaitTerminationSeconds) {
    ThreadPoolTaskScheduler taskScheduler = new ThreadPoolTaskScheduler();
    taskScheduler.setPoolSize(poolSize);
    taskScheduler.setThreadNamePrefix(threadNamePrefix);
    taskScheduler.setWaitForTasksToCompleteOnShutdown(true);
    taskScheduler.setAwaitTerminationSeconds(awaitTerminationSeconds);
    // 兜底：调度方法里已经各自 try/catch，这里是最后一道日志
    taskScheduler.setErrorHandler(t -> log.error("scheduled task failed.", t));
    log.info("task scheduler initialized, poolSize: [{}], threadNamePrefix: [{}], awaitTerminationSeconds: [{}].",
            poolSize, threadNamePrefix, awaitTerminationSeconds);
    return taskScheduler;
  }

}
