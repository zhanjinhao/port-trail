package cn.addenda.porttrail.server.test.task;

import cn.addenda.porttrail.server.PortTrailServerApplication;
import io.lettuce.core.cluster.api.StatefulRedisClusterConnection;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * {@code write-mode=redis}：计数先写 Redis，按 flush-interval-ms 异步落库。
 *
 * <p>清理相关的公共用例在 {@link AbstractSignatureCountWriterTest}。
 */
@SpringBootTest(classes = PortTrailServerApplication.class,
        properties = {
                "port-trail.task.signature-count.write-mode=redis",
                "port-trail.task.signature-count.redis.flush-interval-ms=200"
        })
class RedisSignatureCountWriterTest extends AbstractSignatureCountWriterTest {

  private static final String PENDING_KEY = "port-trail:signature-count:pending";

  @Autowired
  private StatefulRedisClusterConnection<String, String> connection;

  @Test
  void testScheduledFlushAppliesPendingDelta() {
    signatureCountWriter.addDelta(SOURCE, signatureHash, 3);
    awaitCount(SOURCE, signatureHash, 3);

    // 负增量（删除数据）也要能正确落库
    signatureCountWriter.addDelta(SOURCE, signatureHash, -2);
    awaitCount(SOURCE, signatureHash, 1);
  }

  @Test
  void testPendingFieldIsDeletedAfterFlushedToZero() {
    String field = SOURCE + "|" + signatureHash;
    signatureCountWriter.addDelta(SOURCE, signatureHash, 3);

    // 这里没有显式 flush：类上的 flush-interval-ms=200 让 writer 在
    // afterSingletonsInstantiated 里注册了定时 flush。DB 的计数只可能由这次 flush
    // 写入，所以 awaitCount 返回时说明 flush 已经执行完；而「取增量 + 减到 0 删 field」
    // 是在同一次 flush 的 Lua 脚本里原子完成的。
    awaitCount(SOURCE, signatureHash, 3);

    // 增量已全部取走，field 不应该继续留在 hash 里
    Assertions.assertFalse(connection.sync().hexists(PENDING_KEY, field));
  }

}
