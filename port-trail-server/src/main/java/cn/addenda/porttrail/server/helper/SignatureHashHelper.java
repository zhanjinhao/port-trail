package cn.addenda.porttrail.server.helper;

/**
 * 重复数据判定用的签名哈希。
 *
 * <p>把参与判重的字段用 {@code \u0001} 拼接后做 SHA-256，输出 64 位小写十六进制，
 * 正好匹配 {@code CHAR(64)}。调用方必须保证「插入时算一次、查询时用同一个方法」，
 * 否则会散成两个 key。
 *
 * @author addenda
 */
public final class SignatureHashHelper {

  /**
   * 用不可能出现在业务字段里的控制字符做分隔符，避免 "a|b"+"c" 与 "a"+"b|c" 拼成同一个串
   */
  private static final String SEPARATOR = "\u0001";

  private SignatureHashHelper() {
  }

  /**
   * servlet 请求的重复判定 key：
   * systemCode、serviceName、env、version、scheme、method、uri、queryString。
   * queryString 可为 null，按空串处理。
   */
  public static String servletRequestSignature(String systemCode, String serviceName, String env,
                                               String version, String scheme, String method,
                                               String uri, String queryString) {
    return sha256Hex(systemCode, serviceName, env, version, scheme, method, uri, queryString);
  }

  /**
   * redis 执行的重复判定 key：systemCode、serviceName、env、commandName、commandArgString。
   */
  public static String redisExecutionSignature(String systemCode, String serviceName, String env,
                                               String commandName, String commandArgString) {
    return sha256Hex(systemCode, serviceName, env, commandName, commandArgString);
  }

  /**
   * http client 请求的重复判定 key：systemCode、serviceName、env、clientName、version、
   * scheme、method、uri、queryString。
   */
  public static String httpClientRequestSignature(String systemCode, String serviceName, String env,
                                                  String clientName, String version, String scheme,
                                                  String method, String uri, String queryString) {
    return sha256Hex(systemCode, serviceName, env, clientName, version, scheme, method, uri, queryString);
  }

  private static String sha256Hex(String... parts) {
    StringBuilder content = new StringBuilder();
    for (int i = 0; i < parts.length; i++) {
      if (i > 0) {
        content.append(SEPARATOR);
      }
      if (parts[i] != null) {
        content.append(parts[i]);
      }
    }
    return Sha256Helper.sha256Hex(content.toString());
  }

}
