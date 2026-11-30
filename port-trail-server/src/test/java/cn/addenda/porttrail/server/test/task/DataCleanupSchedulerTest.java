package cn.addenda.porttrail.server.test.task;

import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.server.PortTrailServerApplication;
import cn.addenda.porttrail.server.config.DataCleanupProperties;
import cn.addenda.porttrail.server.curd.DbConfigEntityCurder;
import cn.addenda.porttrail.server.entity.DbConfigEntity;
import cn.addenda.porttrail.server.entity.EntryPointEntity;
import cn.addenda.porttrail.server.entity.EntryPointSnapshotEntity;
import cn.addenda.porttrail.server.entity.HttpClientExecutionRequestEntity;
import cn.addenda.porttrail.server.entity.HttpClientExecutionResponseEntity;
import cn.addenda.porttrail.server.entity.PreparedStatementExecutionEntity;
import cn.addenda.porttrail.server.entity.PreparedStatementParameterEntity;
import cn.addenda.porttrail.server.entity.RedisExecutionEntity;
import cn.addenda.porttrail.server.entity.ServletExecutionRequestEntity;
import cn.addenda.porttrail.server.entity.ServletExecutionResponseEntity;
import cn.addenda.porttrail.server.entity.StatementExecutionEntity;
import cn.addenda.porttrail.server.entity.StatementSqlEntity;
import cn.addenda.porttrail.server.mapper.EntryPointEntityMapper;
import cn.addenda.porttrail.server.mapper.EntryPointSnapshotEntityMapper;
import cn.addenda.porttrail.server.mapper.HttpClientExecutionRequestEntityMapper;
import cn.addenda.porttrail.server.mapper.HttpClientExecutionResponseEntityMapper;
import cn.addenda.porttrail.server.mapper.PreparedStatementExecutionEntityMapper;
import cn.addenda.porttrail.server.mapper.PreparedStatementParameterEntityMapper;
import cn.addenda.porttrail.server.mapper.RedisExecutionEntityMapper;
import cn.addenda.porttrail.server.mapper.ServletExecutionRequestEntityMapper;
import cn.addenda.porttrail.server.mapper.ServletExecutionResponseEntityMapper;
import cn.addenda.porttrail.server.mapper.StatementExecutionEntityMapper;
import cn.addenda.porttrail.server.mapper.StatementSqlEntityMapper;
import cn.addenda.porttrail.server.task.DataCleanupScheduler;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * {@link DataCleanupScheduler} 的集成测试：连真实 MySQL，覆盖 7 类清理目标。
 *
 * <p>测试环境的定时调度统一在 {@code src/test/resources/application.properties} 里关掉了，
 * 这里只直接调 scheduler 的方法，避免和其它用例互相干扰。
 *
 * <p>两个造数据的手法：
 * <ul>
 *   <li>测试环境的 {@code port-trail.task.cleanup.batch-size} 调到 100000，清理的第一批就能覆盖整张表，
 *       不依赖过期记录的 ID 位置；</li>
 *   <li>审计字段 {@code create_dt} 由拦截器在 insert 时写成 now(3)，所以要显式回填成历史时间。</li>
 * </ul>
 *
 * <p>注意：清理是全局的，运行本用例会顺带删掉库里所有入库超过保留期的对应数据——这正是任务本身的行为。
 */
@SpringBootTest(classes = PortTrailServerApplication.class)
@Sql(executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD, statements = {
        "delete from t_db_config_entity where connection_port_trail_id like 'pt-it-%'",
        "delete from t_prepared_statement_parameter_entity where prepared_statement_execution_id in "
                + "(select id from t_prepared_statement_execution_entity where connection_port_trail_id like 'pt-it-%')",
        "delete from t_prepared_statement_execution_entity where connection_port_trail_id like 'pt-it-%'",
        "delete from t_statement_sql_entity where statement_execution_id in "
                + "(select id from t_statement_execution_entity where connection_port_trail_id like 'pt-it-%')",
        "delete from t_statement_execution_entity where connection_port_trail_id like 'pt-it-%'",
        "delete from t_redis_execution_entity where entry_point_snapshot_id in "
                + "(select id from t_entry_point_snapshot_entity where thread_name like 'pt-it-%')",
        "delete from t_http_client_execution_request_entity where entry_point_snapshot_id in "
                + "(select id from t_entry_point_snapshot_entity where thread_name like 'pt-it-%')",
        "delete from t_http_client_execution_response_entity where entry_point_snapshot_id in "
                + "(select id from t_entry_point_snapshot_entity where thread_name like 'pt-it-%')",
        "delete from t_servlet_execution_request_entity where entry_point_snapshot_id in "
                + "(select id from t_entry_point_snapshot_entity where thread_name like 'pt-it-%')",
        "delete from t_servlet_execution_response_entity where entry_point_snapshot_id in "
                + "(select id from t_entry_point_snapshot_entity where thread_name like 'pt-it-%')",
        "delete from t_entry_point_entity where entry_point_snapshot_id in "
                + "(select id from t_entry_point_snapshot_entity where thread_name like 'pt-it-%')",
        "delete from t_entry_point_snapshot_entity where thread_name like 'pt-it-%'"
})
class DataCleanupSchedulerTest {

  @Autowired
  private DataCleanupScheduler cleanupScheduler;

  @Autowired
  private DataCleanupProperties cleanupProperties;

  @Autowired
  private PlatformTransactionHelper transactionHelper;

  @Autowired
  private PreparedStatementExecutionEntityMapper preparedStatementExecutionEntityMapper;

  @Autowired
  private PreparedStatementParameterEntityMapper preparedStatementParameterEntityMapper;

  @Autowired
  private StatementExecutionEntityMapper statementExecutionEntityMapper;

  @Autowired
  private StatementSqlEntityMapper statementSqlEntityMapper;

  @Autowired
  private RedisExecutionEntityMapper redisExecutionEntityMapper;

  @Autowired
  private HttpClientExecutionRequestEntityMapper httpClientExecutionRequestEntityMapper;

  @Autowired
  private HttpClientExecutionResponseEntityMapper httpClientExecutionResponseEntityMapper;

  @Autowired
  private ServletExecutionRequestEntityMapper servletExecutionRequestEntityMapper;

  @Autowired
  private ServletExecutionResponseEntityMapper servletExecutionResponseEntityMapper;

  @Autowired
  private EntryPointSnapshotEntityMapper entryPointSnapshotEntityMapper;

  @Autowired
  private EntryPointEntityMapper entryPointEntityMapper;

  @Autowired
  private DbConfigEntityCurder dbConfigEntityCurder;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  /**
   * 本次用例的标记，用于 @Sql 清理
   */
  private String marker;

  /**
   * 连接时写入的 DbConfig 也引用一个 entry_point 快照，清理不能误删它
   */
  private EntryPointSnapshotEntity dbConfigSnapshot;

  @BeforeEach
  void setUp() {
    marker = "pt-it-" + UUID.randomUUID();

    dbConfigSnapshot = insertSnapshot();
    DbConfigEntity dbConfig = DbConfigEntity.ofParam();
    dbConfig.setSystemCode("SYS_IT");
    dbConfig.setServiceName("svc_it");
    dbConfig.setImageName("image_it");
    dbConfig.setEnv("sit");
    dbConfig.setInstanceId(marker);
    dbConfig.setDataSourcePortTrailId(marker);
    dbConfig.setConnectionPortTrailId(marker);
    dbConfig.setStatementPortTrailId(marker);
    dbConfig.setJdbcUrl("jdbc:mysql://localhost:3306/it");
    dbConfig.setUser("it");
    dbConfig.setPassword("it");
    dbConfig.setDriverName("com.mysql.cj.jdbc.Driver");
    dbConfig.setEntryPointSnapshotId(dbConfigSnapshot.getId());
    transactionHelper.doTransaction(() -> dbConfigEntityCurder.insert(dbConfig));
  }

  // ================== prepared statement execution ==================

  @Test
  void testCleanupPreparedStatementExecutionWithChildren() {
    PreparedExecutionData expired = insertPreparedExecution(
            expiredTime());
    PreparedExecutionData fresh = insertPreparedExecution(LocalDateTime.now());

    cleanupScheduler.cleanupPreparedStatementExecution();

    // 过期的执行记录及其参数、entry_point、快照都被物理删除
    Assertions.assertNull(preparedStatementExecutionEntityMapper.queryById(expired.executionId));
    Assertions.assertNull(preparedStatementParameterEntityMapper.queryById(expired.parameterId));
    Assertions.assertNull(entryPointEntityMapper.queryById(expired.entryPointId));
    Assertions.assertNull(entryPointSnapshotEntityMapper.queryById(expired.snapshotId));

    // 保留期内的数据不受影响
    Assertions.assertNotNull(preparedStatementExecutionEntityMapper.queryById(fresh.executionId));
    Assertions.assertNotNull(preparedStatementParameterEntityMapper.queryById(fresh.parameterId));
    Assertions.assertNotNull(entryPointEntityMapper.queryById(fresh.entryPointId));
    Assertions.assertNotNull(entryPointSnapshotEntityMapper.queryById(fresh.snapshotId));

    // db_config 引用的快照不受影响（它不是任何执行记录的快照）
    Assertions.assertNotNull(entryPointSnapshotEntityMapper.queryById(dbConfigSnapshot.getId()));
  }

  @Test
  void testCleanupIsIdempotent() {
    PreparedExecutionData expired = insertPreparedExecution(
            expiredTime());

    cleanupScheduler.cleanupPreparedStatementExecution();
    Assertions.assertNull(preparedStatementExecutionEntityMapper.queryById(expired.executionId));

    // 没有可清理的数据时再跑一次，不报错
    cleanupScheduler.cleanupPreparedStatementExecution();
    Assertions.assertNull(preparedStatementExecutionEntityMapper.queryById(expired.executionId));
  }

  // ================== statement execution ==================

  @Test
  void testCleanupStatementExecutionWithChildren() {
    StatementExecutionData expired = insertStatementExecution(
            expiredTime());
    StatementExecutionData fresh = insertStatementExecution(LocalDateTime.now());

    cleanupScheduler.cleanupStatementExecution();

    Assertions.assertNull(statementExecutionEntityMapper.queryById(expired.executionId));
    Assertions.assertNull(statementSqlEntityMapper.queryById(expired.sqlId));
    Assertions.assertNull(entryPointSnapshotEntityMapper.queryById(expired.snapshotId));

    Assertions.assertNotNull(statementExecutionEntityMapper.queryById(fresh.executionId));
    Assertions.assertNotNull(statementSqlEntityMapper.queryById(fresh.sqlId));
    Assertions.assertNotNull(entryPointSnapshotEntityMapper.queryById(fresh.snapshotId));
  }

  // ================== redis / http client / servlet ==================

  @Test
  void testCleanupRedisExecutionWithSnapshot() {
    SingleTableData expired = insertRedisExecution(
            expiredTime());
    SingleTableData fresh = insertRedisExecution(LocalDateTime.now());

    cleanupScheduler.cleanupRedisExecution();

    assertSingleTableCleaned(redisExecutionEntityMapper::queryById, expired, fresh);
  }

  @Test
  void testCleanupHttpClientExecutionRequestWithSnapshot() {
    SingleTableData expired = insertHttpClientExecutionRequest(
            expiredTime());
    SingleTableData fresh = insertHttpClientExecutionRequest(LocalDateTime.now());

    cleanupScheduler.cleanupHttpClientExecutionRequest();

    assertSingleTableCleaned(httpClientExecutionRequestEntityMapper::queryById, expired, fresh);
  }

  @Test
  void testCleanupHttpClientExecutionResponseWithSnapshot() {
    SingleTableData expired = insertHttpClientExecutionResponse(
            expiredTime());
    SingleTableData fresh = insertHttpClientExecutionResponse(LocalDateTime.now());

    cleanupScheduler.cleanupHttpClientExecutionResponse();

    assertSingleTableCleaned(httpClientExecutionResponseEntityMapper::queryById, expired, fresh);
  }

  @Test
  void testCleanupServletExecutionRequestWithSnapshot() {
    SingleTableData expired = insertServletExecutionRequest(
            expiredTime());
    SingleTableData fresh = insertServletExecutionRequest(LocalDateTime.now());

    cleanupScheduler.cleanupServletExecutionRequest();

    assertSingleTableCleaned(servletExecutionRequestEntityMapper::queryById, expired, fresh);
  }

  @Test
  void testCleanupServletExecutionResponseWithSnapshot() {
    SingleTableData expired = insertServletExecutionResponse(
            expiredTime());
    SingleTableData fresh = insertServletExecutionResponse(LocalDateTime.now());

    cleanupScheduler.cleanupServletExecutionResponse();

    assertSingleTableCleaned(servletExecutionResponseEntityMapper::queryById, expired, fresh);
  }

  private void assertSingleTableCleaned(java.util.function.Function<Long, Object> queryById,
                                        SingleTableData expired, SingleTableData fresh) {
    // 单表 + 快照类型：主记录和快照一起删
    Assertions.assertNull(queryById.apply(expired.executionId));
    Assertions.assertNull(entryPointSnapshotEntityMapper.queryById(expired.snapshotId));

    // 保留期内的数据不受影响
    Assertions.assertNotNull(queryById.apply(fresh.executionId));
    Assertions.assertNotNull(entryPointSnapshotEntityMapper.queryById(fresh.snapshotId));
  }

  // ================== 辅助 ==================

  /**
   * 过期时间从生产配置推导，避免测试里写死保留期和 {@code application.yml} 不一致。
   * 比保留期再多 1 小时，确保一定过期；"未过期"的数据用 {@link LocalDateTime#now()} 造，天然在保留期内。
   */
  private LocalDateTime expiredTime() {
    return LocalDateTime.now().minusHours(cleanupProperties.getRetentionHours() + 1);
  }

  private EntryPointSnapshotEntity insertSnapshot() {
    EntryPointSnapshotEntity snapshot = EntryPointSnapshotEntity.ofParam();
    snapshot.setThreadName(marker);
    // trace_id 是 char(32)，用去掉横线的 UUID
    snapshot.setTraceId(UUID.randomUUID().toString().replace("-", ""));
    snapshot.setSeqId(0L);
    transactionHelper.doTransaction(() -> entryPointSnapshotEntityMapper.insert(snapshot));
    return snapshot;
  }

  private Long insertEntryPoint(Long snapshotId) {
    EntryPointEntity entryPoint = EntryPointEntity.ofParam();
    entryPoint.setEntryPointType("HTTP");
    entryPoint.setDetail("/cleanup-test");
    entryPoint.setEntryId(0L);
    entryPoint.setEntryPointSnapshotId(snapshotId);
    transactionHelper.doTransaction(() -> entryPointEntityMapper.insert(entryPoint));
    return entryPoint.getId();
  }

  /**
   * 造一条 prepared 执行记录：snapshot → entry_point → execution → parameter
   *
   * @param createDt    入库时间，insert 后显式回填到 {@code create_dt}
   */
  private PreparedExecutionData insertPreparedExecution(LocalDateTime createDt) {
    PreparedExecutionData data = new PreparedExecutionData();

    EntryPointSnapshotEntity snapshot = insertSnapshot();
    data.snapshotId = snapshot.getId();
    data.entryPointId = insertEntryPoint(snapshot.getId());

    PreparedStatementExecutionEntity execution = PreparedStatementExecutionEntity.ofParam();
    execution.setSystemCode("SYS_IT");
    execution.setServiceName("svc_it");
    execution.setImageName("image_it");
    execution.setEnv("sit");
    execution.setInstanceId(marker);
    execution.setDataSourcePortTrailId(marker);
    execution.setConnectionPortTrailId(marker);
    execution.setStatementPortTrailId(marker);
    execution.setParameterizedSql("select id from t_db_config_entity where id = ?");
    execution.setStatementState("SUCCESS");
    execution.setTxId(marker);
    execution.setStart(createDt);
    execution.setEnd(createDt.plusSeconds(1));
    execution.setCost(1000);
    execution.setEntryPointSnapshotId(snapshot.getId());
    transactionHelper.doTransaction(() -> preparedStatementExecutionEntityMapper.insert(execution));
    data.executionId = execution.getId();

    backdateCreateDt("t_prepared_statement_execution_entity", data.executionId, createDt);

    PreparedStatementParameterEntity parameter = PreparedStatementParameterEntity.ofParam();
    parameter.setPreparedStatementExecutionId(data.executionId);
    parameter.setParameterJson("{}");
    parameter.setParameterBytes(new byte[]{1});
    parameter.setCapacity(0);
    parameter.setOrderInStatement(0);
    parameter.setOrderInConnection(0);
    transactionHelper.doTransaction(() -> preparedStatementParameterEntityMapper.insert(parameter));
    data.parameterId = parameter.getId();

    return data;
  }

  /**
   * 造一条 statement 执行记录：snapshot → entry_point → execution → statement_sql
   */
  private StatementExecutionData insertStatementExecution(LocalDateTime createDt) {
    StatementExecutionData data = new StatementExecutionData();

    EntryPointSnapshotEntity snapshot = insertSnapshot();
    insertEntryPoint(snapshot.getId());
    data.snapshotId = snapshot.getId();

    StatementExecutionEntity execution = StatementExecutionEntity.ofParam();
    execution.setSystemCode("SYS_IT");
    execution.setServiceName("svc_it");
    execution.setImageName("image_it");
    execution.setEnv("sit");
    execution.setInstanceId(marker);
    execution.setDataSourcePortTrailId(marker);
    execution.setConnectionPortTrailId(marker);
    execution.setStatementPortTrailId(marker);
    execution.setStatementState("SUCCESS");
    execution.setTxId(marker);
    execution.setStart(createDt);
    execution.setEnd(createDt.plusSeconds(1));
    execution.setCost(1000);
    execution.setEntryPointSnapshotId(snapshot.getId());
    transactionHelper.doTransaction(() -> statementExecutionEntityMapper.insert(execution));
    data.executionId = execution.getId();

    backdateCreateDt("t_statement_execution_entity", data.executionId, createDt);

    StatementSqlEntity statementSql = StatementSqlEntity.ofParam();
    statementSql.setStatementExecutionId(data.executionId);
    statementSql.setSql("select 1");
    statementSql.setOrderInStatement(0);
    statementSql.setOrderInConnection(0);
    transactionHelper.doTransaction(() -> statementSqlEntityMapper.insert(statementSql));
    data.sqlId = statementSql.getId();

    return data;
  }

  /**
   * 造一条 redis 执行记录：snapshot → entry_point → redis_execution
   */
  private SingleTableData insertRedisExecution(LocalDateTime createDt) {
    SingleTableData data = new SingleTableData();

    EntryPointSnapshotEntity snapshot = insertSnapshot();
    insertEntryPoint(snapshot.getId());
    data.snapshotId = snapshot.getId();

    RedisExecutionEntity execution = RedisExecutionEntity.ofParam();
    execution.setSystemCode("SYS_IT");
    execution.setServiceName("svc_it");
    execution.setImageName("image_it");
    execution.setEnv("sit");
    execution.setInstanceId(marker);
    execution.setResultType("STRING");
    execution.setCommandName("GET");
    execution.setCommandArgString("it-key");
    execution.setPeer("127.0.0.1:6379");
    execution.setResultText("it-value");
    execution.setStartTime(createDt);
    execution.setEndTime(createDt.plusNanos(1_000_000));
    execution.setCost(1);
    execution.setEntryPointSnapshotId(snapshot.getId());
    transactionHelper.doTransaction(() -> redisExecutionEntityMapper.insert(execution));
    data.executionId = execution.getId();

    backdateCreateDt("t_redis_execution_entity", data.executionId, createDt);
    return data;
  }

  /**
   * 造一条 http client 请求记录：snapshot → entry_point → http_client_execution_request
   */
  private SingleTableData insertHttpClientExecutionRequest(LocalDateTime createDt) {
    SingleTableData data = new SingleTableData();

    EntryPointSnapshotEntity snapshot = insertSnapshot();
    insertEntryPoint(snapshot.getId());
    data.snapshotId = snapshot.getId();

    HttpClientExecutionRequestEntity execution = HttpClientExecutionRequestEntity.ofParam();
    execution.setSystemCode("SYS_IT");
    execution.setServiceName("svc_it");
    execution.setImageName("image_it");
    execution.setEnv("sit");
    execution.setInstanceId(marker);
    execution.setExecutionId(marker);
    execution.setClientName("it-client");
    execution.setVersion("HTTP/1.1");
    execution.setScheme("http");
    execution.setMethod("GET");
    execution.setUri("/cleanup-test");
    execution.setQueryString("id=1");
    execution.setContentType("application/json");
    execution.setCharsetEncoding("UTF-8");
    execution.setDateTime(createDt);
    execution.setContentLength(0);
    execution.setLocale("zh_CN");
    execution.setHeaders("{}");
    execution.setBody(new byte[]{1});
    execution.setBodyText("{}");
    execution.setCurl("curl http://localhost/cleanup-test");
    execution.setEntryPointSnapshotId(snapshot.getId());
    transactionHelper.doTransaction(() -> httpClientExecutionRequestEntityMapper.insert(execution));
    data.executionId = execution.getId();

    backdateCreateDt("t_http_client_execution_request_entity", data.executionId, createDt);
    return data;
  }

  /**
   * 造一条 http client 响应记录：snapshot → entry_point → http_client_execution_response
   */
  private SingleTableData insertHttpClientExecutionResponse(LocalDateTime createDt) {
    SingleTableData data = new SingleTableData();

    EntryPointSnapshotEntity snapshot = insertSnapshot();
    insertEntryPoint(snapshot.getId());
    data.snapshotId = snapshot.getId();

    HttpClientExecutionResponseEntity execution = HttpClientExecutionResponseEntity.ofParam();
    execution.setSystemCode("SYS_IT");
    execution.setServiceName("svc_it");
    execution.setImageName("image_it");
    execution.setEnv("sit");
    execution.setInstanceId(marker);
    execution.setExecutionId(marker);
    execution.setClientName("it-client");
    execution.setContentType("application/json");
    execution.setCharsetEncoding("UTF-8");
    execution.setDateTime(createDt);
    execution.setContentLength(0);
    execution.setLocale("zh_CN");
    execution.setStatus(200);
    execution.setHeaders("{}");
    execution.setBody(new byte[]{1});
    execution.setBodyText("{}");
    execution.setEntryPointSnapshotId(snapshot.getId());
    transactionHelper.doTransaction(() -> httpClientExecutionResponseEntityMapper.insert(execution));
    data.executionId = execution.getId();

    backdateCreateDt("t_http_client_execution_response_entity", data.executionId, createDt);
    return data;
  }

  /**
   * 造一条 servlet 请求记录：snapshot → entry_point → servlet_execution_request
   */
  private SingleTableData insertServletExecutionRequest(LocalDateTime createDt) {
    SingleTableData data = new SingleTableData();

    EntryPointSnapshotEntity snapshot = insertSnapshot();
    insertEntryPoint(snapshot.getId());
    data.snapshotId = snapshot.getId();

    ServletExecutionRequestEntity execution = ServletExecutionRequestEntity.ofParam();
    execution.setSystemCode("SYS_IT");
    execution.setServiceName("svc_it");
    execution.setImageName("image_it");
    execution.setEnv("sit");
    execution.setInstanceId(marker);
    execution.setExecutionId(marker);
    execution.setVersion("HTTP/1.1");
    execution.setScheme("http");
    execution.setMethod("GET");
    execution.setUri("/cleanup-test");
    execution.setQueryString("id=1");
    execution.setContentType("application/json");
    execution.setCharsetEncoding("UTF-8");
    execution.setDateTime(createDt);
    execution.setAllContentLength(0);
    execution.setContentLength(0);
    execution.setLocale("zh_CN");
    execution.setHeaders("{}");
    execution.setBody(new byte[]{1});
    execution.setBodyText("{}");
    execution.setCurl("curl http://localhost/cleanup-test");
    execution.setEntryPointSnapshotId(snapshot.getId());
    transactionHelper.doTransaction(() -> servletExecutionRequestEntityMapper.insert(execution));
    data.executionId = execution.getId();

    backdateCreateDt("t_servlet_execution_request_entity", data.executionId, createDt);
    return data;
  }

  /**
   * 造一条 servlet 响应记录：snapshot → entry_point → servlet_execution_response
   */
  private SingleTableData insertServletExecutionResponse(LocalDateTime createDt) {
    SingleTableData data = new SingleTableData();

    EntryPointSnapshotEntity snapshot = insertSnapshot();
    insertEntryPoint(snapshot.getId());
    data.snapshotId = snapshot.getId();

    ServletExecutionResponseEntity execution = ServletExecutionResponseEntity.ofParam();
    execution.setSystemCode("SYS_IT");
    execution.setServiceName("svc_it");
    execution.setImageName("image_it");
    execution.setEnv("sit");
    execution.setInstanceId(marker);
    execution.setExecutionId(marker);
    execution.setContentType("application/json");
    execution.setCharsetEncoding("UTF-8");
    execution.setDateTime(createDt);
    execution.setContentLength(0);
    execution.setLocale("zh_CN");
    execution.setStatus(200);
    execution.setHeaders("{}");
    execution.setBody(new byte[]{1});
    execution.setBodyText("{}");
    execution.setEntryPointSnapshotId(snapshot.getId());
    transactionHelper.doTransaction(() -> servletExecutionResponseEntityMapper.insert(execution));
    data.executionId = execution.getId();

    backdateCreateDt("t_servlet_execution_response_entity", data.executionId, createDt);
    return data;
  }

  /**
   * create_dt 由基座在 insert 时写成 now(3)，这里回填成历史时间。
   * 数据源 auto-commit=false，裸 JdbcTemplate 不提交，必须包在事务里
   */
  private void backdateCreateDt(String tableName, Long id, LocalDateTime createDt) {
    transactionHelper.doTransaction(() -> jdbcTemplate.update(
            "update " + tableName + " set create_dt = ? where id = ?",
            Timestamp.valueOf(createDt), id));
  }

  private static final class PreparedExecutionData {

    private Long executionId;

    private Long parameterId;

    private Long snapshotId;

    private Long entryPointId;

  }

  private static final class StatementExecutionData {

    private Long executionId;

    private Long sqlId;

    private Long snapshotId;

  }

  private static final class SingleTableData {

    private Long executionId;

    private Long snapshotId;

  }

}
