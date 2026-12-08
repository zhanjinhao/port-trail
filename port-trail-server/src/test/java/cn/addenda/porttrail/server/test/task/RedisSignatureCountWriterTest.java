package cn.addenda.porttrail.server.test.task;

import cn.addenda.porttrail.server.PortTrailServerApplication;
import org.junit.jupiter.api.Test;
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

  @Test
  void testScheduledFlushAppliesPendingDelta() {
    signatureCountWriter.addDelta(SOURCE, signatureHash, 3);
    awaitCount(SOURCE, signatureHash, 3);

    // 负增量（删除数据）也要能正确落库
    signatureCountWriter.addDelta(SOURCE, signatureHash, -2);
    awaitCount(SOURCE, signatureHash, 1);
  }

}
