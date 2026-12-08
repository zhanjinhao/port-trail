package cn.addenda.porttrail.server.test.task;

import cn.addenda.porttrail.server.PortTrailServerApplication;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * {@code write-mode=db}：每次 addDelta 直接对 MySQL 自增，没有缓冲。
 *
 * <p>清理相关的公共用例在 {@link AbstractSignatureCountWriterTest}。
 */
@SpringBootTest(classes = PortTrailServerApplication.class,
        properties = "port-trail.task.signature-count.write-mode=db")
class DbSignatureCountWriterTest extends AbstractSignatureCountWriterTest {

  @Test
  void testAddDeltaAppliedImmediately() {
    signatureCountWriter.addDelta(SOURCE, signatureHash, 3);
    // 直写模式没有缓冲，不需要等待
    Assertions.assertEquals(3L, count(SOURCE, signatureHash));

    signatureCountWriter.addDelta(SOURCE, signatureHash, -2);
    Assertions.assertEquals(1L, count(SOURCE, signatureHash));
  }

}
