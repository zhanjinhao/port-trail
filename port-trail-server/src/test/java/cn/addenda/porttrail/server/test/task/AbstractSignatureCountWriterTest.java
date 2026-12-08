package cn.addenda.porttrail.server.test.task;

import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.config.SignatureCountProperties;
import cn.addenda.porttrail.server.entity.EntryPointEntity;
import cn.addenda.porttrail.server.entity.EntryPointSnapshotEntity;
import cn.addenda.porttrail.server.entity.HttpClientExecutionRequestEntity;
import cn.addenda.porttrail.server.entity.HttpClientExecutionResponseEntity;
import cn.addenda.porttrail.server.entity.RedisExecutionEntity;
import cn.addenda.porttrail.server.entity.ServletExecutionRequestEntity;
import cn.addenda.porttrail.server.entity.ServletExecutionResponseEntity;
import cn.addenda.porttrail.server.entity.SignatureCountEntity;
import cn.addenda.porttrail.server.helper.SignatureCountWriter;
import cn.addenda.porttrail.server.helper.SignatureHashHelper;
import cn.addenda.porttrail.server.mapper.EntryPointEntityMapper;
import cn.addenda.porttrail.server.mapper.EntryPointSnapshotEntityMapper;
import cn.addenda.porttrail.server.mapper.HttpClientExecutionRequestEntityMapper;
import cn.addenda.porttrail.server.mapper.HttpClientExecutionResponseEntityMapper;
import cn.addenda.porttrail.server.mapper.RedisExecutionEntityMapper;
import cn.addenda.porttrail.server.mapper.ServletExecutionRequestEntityMapper;
import cn.addenda.porttrail.server.mapper.ServletExecutionResponseEntityMapper;
import cn.addenda.porttrail.server.mapper.SignatureCountEntityMapper;
import cn.addenda.porttrail.server.task.CleanupTarget;
import cn.addenda.porttrail.server.task.HttpClientExecutionRequestSignatureCleanupTask;
import cn.addenda.porttrail.server.task.RedisExecutionSignatureCleanupTask;
import cn.addenda.porttrail.server.task.ServletExecutionRequestSignatureCleanupTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;

/**
 * 签名计数 + 按 count 清理的公共集成测试：真实 MySQL + Redis。
 *
 * <p>两个子类（{@code RedisSignatureCountWriterTest} / {@code DbSignatureCountWriterTest}）
 * 分别装配两种 {@code SignatureCountWriter} 实现，跑同一组清理用例：
 * <ul>
 *   <li>按 count 清理只保留最近 N 条，同时删掉对应的响应和快照；</li>
 *   <li>保留期清理（按 create_dt）删除数据后，计数会递减。</li>
 * </ul>
 *
 * <p>{@code @Sql} 的清理语句放在本类上，子类继承后生效。
 */
@Sql(executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD, statements = {
        "delete from t_servlet_execution_response_entity where execution_id like 'pt-sc-%'",
        "delete from t_servlet_execution_request_entity where execution_id like 'pt-sc-%'",
        "delete from t_http_client_execution_response_entity where execution_id like 'pt-sc-%'",
        "delete from t_http_client_execution_request_entity where execution_id like 'pt-sc-%'",
        "delete from t_redis_execution_entity where entry_point_snapshot_id in "
                + "(select id from t_entry_point_snapshot_entity where thread_name like 'pt-sc-%')",
        "delete from t_entry_point_entity where entry_point_snapshot_id in "
                + "(select id from t_entry_point_snapshot_entity where thread_name like 'pt-sc-%')",
        "delete from t_entry_point_snapshot_entity where thread_name like 'pt-sc-%'"
})
abstract class AbstractSignatureCountWriterTest {

  protected static final String SOURCE = SignatureCountEntity.SERVLET_EXECUTION;

  @Autowired
  protected SignatureCountWriter signatureCountWriter;

  @Autowired
  private SignatureCountEntityMapper signatureCountEntityMapper;

  @Autowired
  private SignatureCountProperties signatureCountProperties;

  @Autowired
  private ServletExecutionRequestSignatureCleanupTask cleanupTask;

  @Autowired
  private RedisExecutionSignatureCleanupTask redisCleanupTask;

  @Autowired
  private HttpClientExecutionRequestSignatureCleanupTask httpClientCleanupTask;

  @Autowired
  private CleanupTarget<ServletExecutionRequestEntity> servletExecutionRequestCleanupTarget;

  @Autowired
  private ServletExecutionRequestEntityMapper servletExecutionRequestEntityMapper;

  @Autowired
  private ServletExecutionResponseEntityMapper servletExecutionResponseEntityMapper;

  @Autowired
  private RedisExecutionEntityMapper redisExecutionEntityMapper;

  @Autowired
  private HttpClientExecutionRequestEntityMapper httpClientExecutionRequestEntityMapper;

  @Autowired
  private HttpClientExecutionResponseEntityMapper httpClientExecutionResponseEntityMapper;

  @Autowired
  private EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper;

  @Autowired
  private EntryPointEntityMapper entryPointEntityMapper;

  @Autowired
  private PlatformTransactionHelper transactionHelper;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  private String marker;

  protected String signatureHash;

  private String redisSignatureHash;

  private String httpSignatureHash;

  @BeforeEach
  void setUp() {
    marker = "pt-sc-" + UUID.randomUUID();
    signatureHash = SignatureHashHelper.servletRequestSignature(
            "SYS_IT", "svc_it", "sit", "HTTP/1.1", "http", "GET", "/pt-sc/test", null);
    redisSignatureHash = SignatureHashHelper.redisExecutionSignature(
            "SYS_IT", "svc_it", "sit", "GET", "pt-sc-key");
    httpSignatureHash = SignatureHashHelper.httpClientRequestSignature(
            "SYS_IT", "svc_it", "sit", "pt-sc-client", "HTTP/1.1", "http", "GET", "/pt-sc/http", null);
  }

  @AfterEach
  void tearDown() {
    // t_signature_count 没有逻辑删除，测试直接物理删；auto-commit=false，必须包事务
    transactionHelper.doTransaction(() -> {
      jdbcTemplate.update("delete from t_signature_count where `source` = ? and signature_hash = ?",
              SOURCE, signatureHash);
      jdbcTemplate.update("delete from t_signature_count where `source` = ? and signature_hash = ?",
              SignatureCountEntity.REDIS_EXECUTION, redisSignatureHash);
      jdbcTemplate.update("delete from t_signature_count where `source` = ? and signature_hash = ?",
              SignatureCountEntity.HTTP_CLIENT_EXECUTION, httpSignatureHash);
    });
  }

  @Test
  void testCountCleanupKeepsLatestN() {
    long keepCount = signatureCountProperties.getServletExecution().getKeepCount();
    int total = (int) keepCount + 2;
    for (int i = 0; i < total; i++) {
      insertRequestAndResponse(i);
    }
    signatureCountWriter.addDelta(SOURCE, signatureHash, total);
    awaitCount(SOURCE, signatureHash, total);

    int deleted = cleanupTask.cleanup();

    // 只留最近 keepCount 条，多出来的 2 条被删；计数同步递减
    Assertions.assertEquals(total - keepCount, deleted);
    awaitCount(SOURCE, signatureHash, keepCount);

    // 最老的两条请求、响应都被删，最新的保留
    Assertions.assertEquals(0L, countRows(
            "select count(*) from t_servlet_execution_request_entity where execution_id = ?", marker + "-0"));
    Assertions.assertEquals(0L, countRows(
            "select count(*) from t_servlet_execution_request_entity where execution_id = ?", marker + "-1"));
    Assertions.assertEquals(1L, countRows(
            "select count(*) from t_servlet_execution_request_entity where execution_id = ?", marker + "-" + (total - 1)));
    Assertions.assertEquals(0L, countRows(
            "select count(*) from t_servlet_execution_response_entity where execution_id = ?", marker + "-0"));
    Assertions.assertEquals(1L, countRows(
            "select count(*) from t_servlet_execution_response_entity where execution_id = ?", marker + "-" + (total - 1)));

    // 请求 + 响应各一条快照：total * 2 条，删掉 2 条请求 + 2 条响应对应的 4 条
    Assertions.assertEquals((total - 2) * 2L, countRows(
            "select count(*) from t_entry_point_snapshot_entity where thread_name like ?", marker + "%"));
  }

  @Test
  void testRetentionDeleteDecrementsCount() {
    insertRequestAndResponse(0);
    insertRequestAndResponse(1);
    signatureCountWriter.addDelta(SOURCE, signatureHash, 2);
    awaitCount(SOURCE, signatureHash, 2);

    Map<String, Object> row = jdbcTemplate.queryForMap(
            "select id, entry_point_snapshot_id from t_servlet_execution_request_entity where execution_id = ?",
            marker + "-0");
    ServletExecutionRequestEntity record = ServletExecutionRequestEntity.ofParam();
    record.setId(((Number) row.get("id")).longValue());
    record.setSignatureHash(signatureHash);
    record.setEntryPointSnapshotId(((Number) row.get("entry_point_snapshot_id")).longValue());

    // 走保留期清理的删除路径（不经过按 count 清理）
    servletExecutionRequestCleanupTarget.physicalDeleteBatch(Collections.singletonList(record));
    awaitCount(SOURCE, signatureHash, 1);
  }

  @Test
  void testRedisCountCleanupKeepsLatestN() {
    String source = SignatureCountEntity.REDIS_EXECUTION;
    long keepCount = signatureCountProperties.getRedisExecution().getKeepCount();
    int total = (int) keepCount + 2;
    for (int i = 0; i < total; i++) {
      insertRedisExecution();
    }
    signatureCountWriter.addDelta(source, redisSignatureHash, total);
    awaitCount(source, redisSignatureHash, total);

    int deleted = redisCleanupTask.cleanup();

    Assertions.assertEquals(total - keepCount, deleted);
    awaitCount(source, redisSignatureHash, keepCount);
    Assertions.assertEquals(keepCount, countRows(
            "select count(*) from t_redis_execution_entity where signature_hash = ?", redisSignatureHash));
    // 每条 redis 记录带一条快照，多出来的 2 条连同快照一起删
    Assertions.assertEquals(keepCount, countRows(
            "select count(*) from t_entry_point_snapshot_entity where thread_name like ?", marker + "%"));
  }

  @Test
  void testHttpClientCountCleanupKeepsLatestN() {
    String source = SignatureCountEntity.HTTP_CLIENT_EXECUTION;
    long keepCount = signatureCountProperties.getHttpClientExecution().getKeepCount();
    int total = (int) keepCount + 2;
    for (int i = 0; i < total; i++) {
      insertHttpClientRequestAndResponse(i);
    }
    signatureCountWriter.addDelta(source, httpSignatureHash, total);
    awaitCount(source, httpSignatureHash, total);

    int deleted = httpClientCleanupTask.cleanup();

    Assertions.assertEquals(total - keepCount, deleted);
    awaitCount(source, httpSignatureHash, keepCount);
    Assertions.assertEquals(keepCount, countRows(
            "select count(*) from t_http_client_execution_request_entity where signature_hash = ?", httpSignatureHash));
    // 响应按 execution_id 同步删除
    Assertions.assertEquals(keepCount, countRows(
            "select count(*) from t_http_client_execution_response_entity where execution_id like ?", marker + "-h%"));
    // 请求 + 响应各一条快照
    Assertions.assertEquals(keepCount * 2, countRows(
            "select count(*) from t_entry_point_snapshot_entity where thread_name like ?", marker + "%"));
  }

  // ================== 辅助 ==================

  protected long count(String source, String hash) {
    SignatureCountEntity entity = signatureCountEntityMapper.queryBySourceAndSignature(source, hash);
    return entity == null ? 0L : entity.getCount();
  }

  /**
   * redis 模式下计数先写 Redis、按 flush-interval-ms 异步落库，这里轮询等待收敛；
   * db 模式下 addDelta 是同步的，第一次查询就能命中。
   */
  protected void awaitCount(String source, String hash, long expected) {
    long deadline = System.currentTimeMillis() + 5000L;
    long actual = count(source, hash);
    while (actual != expected && System.currentTimeMillis() < deadline) {
      try {
        Thread.sleep(50L);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        break;
      }
      actual = count(source, hash);
    }
    Assertions.assertEquals(expected, actual);
  }

  private long countRows(String sql, Object... args) {
    Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
    return value == null ? 0L : value;
  }

  private Long insertSnapshot() {
    EntryPointSnapshotEntity snapshot = EntryPointSnapshotEntity.ofParam();
    snapshot.setThreadName(marker);
    // trace_id 是 char(32)
    snapshot.setTraceId(UUID.randomUUID().toString().replace("-", ""));
    snapshot.setSeqId(0L);
    transactionHelper.doTransaction(() -> entryPointSnapshotEntityMapper.insert(snapshot));
    return snapshot.getId();
  }

  private void insertEntryPoint(Long snapshotId) {
    EntryPointEntity entryPoint = EntryPointEntity.ofParam();
    entryPoint.setEntryPointType("HTTP");
    entryPoint.setDetail("/pt-sc/test");
    entryPoint.setEntryId(0L);
    entryPoint.setEntryPointSnapshotId(snapshotId);
    transactionHelper.doTransaction(() -> entryPointEntityMapper.insert(entryPoint));
  }

  /**
   * 造一对请求/响应：各自带一条快照和 entry_point，execution_id 相同
   */
  private void insertRequestAndResponse(int index) {
    String executionId = marker + "-" + index;
    LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);

    Long requestSnapshotId = insertSnapshot();
    insertEntryPoint(requestSnapshotId);

    ServletExecutionRequestEntity request = ServletExecutionRequestEntity.ofParam();
    request.setSignatureHash(signatureHash);
    request.setSystemCode("SYS_IT");
    request.setServiceName("svc_it");
    request.setImageName("image_it");
    request.setEnv("sit");
    request.setInstanceId(marker);
    request.setExecutionId(executionId);
    request.setVersion("HTTP/1.1");
    request.setScheme("http");
    request.setMethod("GET");
    request.setUri("/pt-sc/test");
    request.setDateTime(now);
    request.setAllContentLength(0);
    request.setContentLength(0);
    request.setLocale("zh_CN");
    request.setEntryPointSnapshotId(requestSnapshotId);
    transactionHelper.doTransaction(() -> servletExecutionRequestEntityMapper.insert(request));

    Long responseSnapshotId = insertSnapshot();
    insertEntryPoint(responseSnapshotId);

    ServletExecutionResponseEntity response = ServletExecutionResponseEntity.ofParam();
    response.setSystemCode("SYS_IT");
    response.setServiceName("svc_it");
    response.setImageName("image_it");
    response.setEnv("sit");
    response.setInstanceId(marker);
    response.setExecutionId(executionId);
    response.setDateTime(now);
    response.setContentLength(0);
    response.setLocale("zh_CN");
    response.setStatus(200);
    response.setEntryPointSnapshotId(responseSnapshotId);
    transactionHelper.doTransaction(() -> servletExecutionResponseEntityMapper.insert(response));
  }

  /**
   * 造一条 redis 执行记录：snapshot → entry_point → redis_execution
   */
  private void insertRedisExecution() {
    Long snapshotId = insertSnapshot();
    insertEntryPoint(snapshotId);
    LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);

    RedisExecutionEntity execution = RedisExecutionEntity.ofParam();
    execution.setSignatureHash(redisSignatureHash);
    execution.setSystemCode("SYS_IT");
    execution.setServiceName("svc_it");
    execution.setImageName("image_it");
    execution.setEnv("sit");
    execution.setInstanceId(marker);
    execution.setResultType("STRING");
    execution.setCommandName("GET");
    execution.setCommandArgString("pt-sc-key");
    execution.setPeer("127.0.0.1:6379");
    execution.setResultText("it-value");
    execution.setStartTime(now);
    execution.setEndTime(now);
    execution.setCost(1);
    execution.setEntryPointSnapshotId(snapshotId);
    transactionHelper.doTransaction(() -> redisExecutionEntityMapper.insert(execution));
  }

  /**
   * 造一对 http client 请求/响应：各自带一条快照和 entry_point，execution_id 相同
   */
  private void insertHttpClientRequestAndResponse(int index) {
    String executionId = marker + "-h" + index;
    LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);

    Long requestSnapshotId = insertSnapshot();
    insertEntryPoint(requestSnapshotId);

    HttpClientExecutionRequestEntity request = HttpClientExecutionRequestEntity.ofParam();
    request.setSignatureHash(httpSignatureHash);
    request.setSystemCode("SYS_IT");
    request.setServiceName("svc_it");
    request.setImageName("image_it");
    request.setEnv("sit");
    request.setInstanceId(marker);
    request.setExecutionId(executionId);
    request.setClientName("pt-sc-client");
    request.setVersion("HTTP/1.1");
    request.setScheme("http");
    request.setMethod("GET");
    request.setUri("/pt-sc/http");
    request.setDateTime(now);
    request.setContentLength(0);
    request.setLocale("zh_CN");
    request.setEntryPointSnapshotId(requestSnapshotId);
    transactionHelper.doTransaction(() -> httpClientExecutionRequestEntityMapper.insert(request));

    Long responseSnapshotId = insertSnapshot();
    insertEntryPoint(responseSnapshotId);

    HttpClientExecutionResponseEntity response = HttpClientExecutionResponseEntity.ofParam();
    response.setSystemCode("SYS_IT");
    response.setServiceName("svc_it");
    response.setImageName("image_it");
    response.setEnv("sit");
    response.setInstanceId(marker);
    response.setExecutionId(executionId);
    response.setClientName("pt-sc-client");
    response.setDateTime(now);
    response.setContentLength(0);
    response.setLocale("zh_CN");
    response.setStatus(200);
    response.setEntryPointSnapshotId(responseSnapshotId);
    transactionHelper.doTransaction(() -> httpClientExecutionResponseEntityMapper.insert(response));
  }

}
