package cn.addenda.porttrail.server.helper;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Collection;

/**
 * 去重记录的去重键计算。
 *
 * <p>去重键 = SHA-256(统计周期 + systemCode + serviceName + env + detail集合 + SQL)。
 * 统计周期是格式化后的字符串，当前固定为 {@code yyyy-MM-dd}，后续可配置粒度。
 * detail 集合来自 entry_point snapshot，按调用链顺序排列（外层入口在前），
 * 顺序是确定的，且顺序本身是区分上下文的信息。
 * <p><b>不排序、不去重</b>：
 * <ul>
 *   <li>顺序有意义：{@code [A, B]} 与 {@code [B, A]} 是不同的调用链；</li>
 *   <li>重复有意义：同一个 entry point 在调用链里出现多次（重复调用、递归）时，
 *       出现次数本身区分上下文，{@code [/a, /b]} 与 {@code [/a, /a, /b]} 必须算出不同的键。</li>
 * </ul>
 *
 * @author addenda
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class AnalyzeDedupHandlerKeySupport {

  private static final String SEPARATOR = "|";

  private static final char[] HEX = "0123456789abcdef".toCharArray();

  /**
   * detail 集合按入参顺序逗号拼接，<b>不排序、不去重</b>；null 元素忽略。入参为 null 时返回空串。
   */
  public static String joinDetails(Collection<String> details) {
    if (details == null || details.isEmpty()) {
      return "";
    }
    StringBuilder builder = new StringBuilder();
    boolean first = true;
    for (String detail : details) {
      if (detail == null) {
        continue;
      }
      if (!first) {
        builder.append(',');
      }
      builder.append(detail);
      first = false;
    }
    return builder.toString();
  }

  /**
   * 去重键。前像按 {@code 统计周期|systemCode|serviceName|env|detail集合|SQL} 拼接后做 SHA-256，
   * 与参数顺序一致。
   */
  public static String computeDedupKey(String statPeriod, String systemCode, String serviceName,
                                       String env, Collection<String> details, String parameterizedSql) {
    String raw = nullToEmpty(statPeriod)
            + SEPARATOR + nullToEmpty(systemCode)
            + SEPARATOR + nullToEmpty(serviceName)
            + SEPARATOR + nullToEmpty(env)
            + SEPARATOR + joinDetails(details)
            + SEPARATOR + nullToEmpty(parameterizedSql);
    return Sha256Helper.sha256Hex(raw);
  }

  public static String computeSqlHash(String parameterizedSql) {
    return Sha256Helper.sha256Hex(nullToEmpty(parameterizedSql));
  }

  private static String nullToEmpty(String s) {
    return s == null ? "" : s;
  }

}
