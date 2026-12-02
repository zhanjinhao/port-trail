package cn.addenda.porttrail.server.test.config;

import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.PortTrailServerApplication;
import cn.addenda.porttrail.server.mapper.EntryPointEntityMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.MyBatisSystemException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 验证 {@code SpringTransactionRequiredInterceptor}：DML 必须在 Spring 事务里执行。
 *
 * <p>用不存在的 ID 删除，事务内只验证不再被拦截，不会真的改数据。
 */
@SpringBootTest(classes = PortTrailServerApplication.class)
class SpringTransactionRequiredInterceptorTest {

  @Autowired
  private EntryPointEntityMapper entryPointEntityMapper;

  @Autowired
  private PlatformTransactionHelper transactionHelper;

  @Test
  void testDmlOutsideTransactionIsRejected() {
    // MyBatis 会把拦截器抛出的异常包成 PersistenceException，再由 mybatis-spring 转成 MyBatisSystemException
    MyBatisSystemException exception = Assertions.assertThrows(MyBatisSystemException.class,
            () -> entryPointEntityMapper.deleteById(Long.MAX_VALUE));

    boolean rejectedByInterceptor = false;
    for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
      if (cause instanceof IllegalStateException
              && cause.getMessage().contains("Spring-managed transaction")) {
        rejectedByInterceptor = true;
        break;
      }
    }
    Assertions.assertTrue(rejectedByInterceptor);
  }

  @Test
  void testDmlInsideTransactionIsAllowed() {
    Integer deleted = transactionHelper.doTransaction(() -> {
      return entryPointEntityMapper.deleteById(Long.MAX_VALUE);
    });
    Assertions.assertEquals(0, deleted.intValue());
  }

}
