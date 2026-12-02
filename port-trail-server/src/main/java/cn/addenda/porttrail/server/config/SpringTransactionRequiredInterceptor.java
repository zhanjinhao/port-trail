package cn.addenda.porttrail.server.config;

import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Plugin;
import org.apache.ibatis.plugin.Signature;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Properties;

/**
 * 禁止在 Spring 事务之外执行 DML。
 *
 * <p>mybatis-spring 的 {@code SqlSessionTemplate} 在「当前线程没有 Spring 事务」时会自行
 * {@code sqlSession.commit(true)}，这个行为没有配置开关。为了让所有事务都由 Spring 管理，
 * 这里把非事务的 DML 直接拦下来：调用方必须用 {@code PlatformTransactionHelper} 或
 * {@code @Transactional} 包一层，而不是悄悄提交。
 *
 * <p>只拦截 {@link Executor#update}（insert / update / delete），查询不受影响；
 * {@code BatchDmlHelper} 这类自行 openSession 的批处理调用的是同一个 Executor，
 * 所以同样受此约束。
 *
 * @author addenda
 */
@Component
@Intercepts(@Signature(type = Executor.class, method = "update",
        args = {MappedStatement.class, Object.class}))
public class SpringTransactionRequiredInterceptor implements Interceptor {

  @Override
  public Object intercept(Invocation invocation) throws Throwable {
    if (!TransactionSynchronizationManager.isActualTransactionActive()) {
      MappedStatement mappedStatement = (MappedStatement) invocation.getArgs()[0];
      throw new IllegalStateException(
              "DML must be executed inside a Spring-managed transaction, mappedStatement: ["
                      + mappedStatement.getId() + "].");
    }
    return invocation.proceed();
  }

  @Override
  public Object plugin(Object target) {
    return Plugin.wrap(target, this);
  }

  @Override
  public void setProperties(Properties properties) {
    // 无配置项
  }

}
