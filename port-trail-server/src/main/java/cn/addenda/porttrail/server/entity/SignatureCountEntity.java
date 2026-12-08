package cn.addenda.porttrail.server.entity;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.io.Serializable;

/**
 * 重复数据签名计数(SignatureCountEntity)实体类。
 *
 * <p>每个 {@code (source, signature_hash)} 一行，{@code count} 是该签名当前的行数。
 * 计数变更先写 Redis 缓冲，由定时任务批量落库；删除数据时按实际删除行数递减。
 *
 * @author addenda
 */
@Setter
@Getter
@ToString
public class SignatureCountEntity extends SimpleBaseModel implements Serializable {

  private static final long serialVersionUID = 1L;

  /**
   * servlet 请求的来源标识（{@link #source} 的取值）
   */
  public static final String SERVLET_EXECUTION = "SERVLET_EXECUTION";

  /**
   * redis 执行的来源标识
   */
  public static final String REDIS_EXECUTION = "REDIS_EXECUTION";

  /**
   * http client 请求的来源标识
   */
  public static final String HTTP_CLIENT_EXECUTION = "HTTP_CLIENT_EXECUTION";

  private Long id;

  /**
   * 数据来源：{@link #SERVLET_EXECUTION}、{@link #REDIS_EXECUTION}、{@link #HTTP_CLIENT_EXECUTION}
   */
  private String source;

  /**
   * 判重字段的 SHA-256
   */
  private String signatureHash;

  /**
   * 当前行数。可能略滞后于真实行数（Redis 里还有未落库的增量）
   */
  private Long count;

  public static SignatureCountEntity ofParam() {
    return new SignatureCountEntity();
  }

}
