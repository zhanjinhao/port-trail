package cn.addenda.porttrail.server.test.task;

import cn.addenda.porttrail.server.task.BatchCleanupExecutor;
import cn.addenda.porttrail.server.task.CleanupTarget;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * {@link BatchCleanupExecutor} 的纯单测：不连库，验证「按 ID 升序取最小的一批、
 * 全都没过期就停、否则只删过期的」这个规则。
 */
class BatchCleanupExecutorTest {

  private static final LocalDateTime EXPIRE_BEFORE = LocalDateTime.of(2026, 1, 2, 0, 0);

  private final BatchCleanupExecutor executor = new BatchCleanupExecutor();

  @Test
  void testEmptyTable() {
    FakeTarget target = new FakeTarget();

    Assertions.assertEquals(0, executor.execute("fake", EXPIRE_BEFORE, 10, 10, target));
    Assertions.assertEquals(1, target.queryCount);
  }

  @Test
  void testNothingExpiredStopsAfterFirstBatch() {
    FakeTarget target = new FakeTarget();
    target.add(1, EXPIRE_BEFORE.plusHours(1));
    target.add(2, EXPIRE_BEFORE.plusHours(2));

    Assertions.assertEquals(0, executor.execute("fake", EXPIRE_BEFORE, 10, 10, target));
    // 最小的一批都没过期 → 不再继续查
    Assertions.assertEquals(1, target.queryCount);
    Assertions.assertTrue(target.deletedIdList.isEmpty());
  }

  @Test
  void testAllExpiredIsDeletedBatchByBatch() {
    FakeTarget target = new FakeTarget();
    for (int i = 1; i <= 5; i++) {
      target.add(i, EXPIRE_BEFORE.minusHours(1));
    }

    Assertions.assertEquals(5, executor.execute("fake", EXPIRE_BEFORE, 2, 10, target));
    Assertions.assertEquals(java.util.Arrays.asList(1L, 2L, 3L, 4L, 5L), target.deletedIdList);
    Assertions.assertTrue(target.data.isEmpty());
  }

  @Test
  void testOnlyExpiredRecordsAreDeletedFromMixedBatch() {
    FakeTarget target = new FakeTarget();
    target.add(1, EXPIRE_BEFORE.plusHours(1));
    target.add(2, EXPIRE_BEFORE.minusHours(1));
    target.add(3, EXPIRE_BEFORE.plusHours(2));
    target.add(4, EXPIRE_BEFORE.minusHours(2));

    Assertions.assertEquals(2, executor.execute("fake", EXPIRE_BEFORE, 4, 10, target));
    Assertions.assertEquals(java.util.Arrays.asList(2L, 4L), target.deletedIdList);

    // 这一批里已经出现未过期的记录 → 边界到了，不再查下一批
    Assertions.assertEquals(1, target.queryCount);

    // 剩下的是未过期的 1、3
    Assertions.assertEquals(java.util.Arrays.asList(1L, 3L),
            target.data.stream().map(record -> record.id).collect(Collectors.toList()));
  }

  @Test
  void testStopsAsSoonAsBatchContainsUnexpiredRecord() {
    FakeTarget target = new FakeTarget();
    target.add(1, EXPIRE_BEFORE.minusHours(1));
    target.add(2, EXPIRE_BEFORE.plusHours(1));
    target.add(3, EXPIRE_BEFORE.plusHours(2));

    Assertions.assertEquals(1, executor.execute("fake", EXPIRE_BEFORE, 2, 10, target));
    // 第一批（1、2）删掉 1 之后还剩未过期的 2 → 边界到了，不再查第二批（2、3）
    Assertions.assertEquals(1, target.queryCount);
    Assertions.assertEquals(java.util.Arrays.asList(1L), target.deletedIdList);
  }

  @Test
  void testNullTimeTreatedAsExpired() {
    FakeTarget target = new FakeTarget();
    target.add(1, null);

    Assertions.assertEquals(1, executor.execute("fake", EXPIRE_BEFORE, 10, 10, target));
    Assertions.assertEquals(java.util.Arrays.asList(1L), target.deletedIdList);
  }

  @Test
  void testMaxBatchesLimits() {
    FakeTarget target = new FakeTarget();
    for (int i = 1; i <= 5; i++) {
      target.add(i, EXPIRE_BEFORE.minusHours(1));
    }

    // 一批只删 1 条、最多 2 批
    Assertions.assertEquals(2, executor.execute("fake", EXPIRE_BEFORE, 1, 2, target));
    Assertions.assertEquals(java.util.Arrays.asList(1L, 2L), target.deletedIdList);
    Assertions.assertEquals(3, target.data.size());
  }

  private static final class Record {

    private final long id;

    private final LocalDateTime time;

    private Record(long id, LocalDateTime time) {
      this.id = id;
      this.time = time;
    }

  }

  /**
   * 内存目标：queryOldest 模拟「按 ID 升序取最小的一批」，physicalDeleteBatch 直接从列表里移除
   */
  private static final class FakeTarget implements CleanupTarget<Record> {

    private final List<Record> data = new ArrayList<>();

    private final List<Long> deletedIdList = new ArrayList<>();

    private int queryCount;

    private void add(long id, LocalDateTime time) {
      data.add(new Record(id, time));
    }

    @Override
    public String name() {
      return "fake";
    }

    @Override
    public List<Record> queryOldest(int limit) {
      queryCount++;
      return new ArrayList<>(data.subList(0, Math.min(limit, data.size())));
    }

    @Override
    public LocalDateTime getRecordTime(Record record) {
      return record.time;
    }

    @Override
    public int physicalDeleteBatch(List<Record> recordList) {
      List<Long> idList = recordList.stream().map(record -> record.id).collect(Collectors.toList());
      deletedIdList.addAll(idList);
      data.removeIf(record -> idList.contains(record.id));
      return idList.size();
    }

  }

}
