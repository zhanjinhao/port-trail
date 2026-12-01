package cn.addenda.porttrail.server.helper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * SHA-256 摘要工具。
 *
 * <p>输出 64 位小写十六进制，正好匹配 {@code CHAR(64)} / {@code VARCHAR(64)}。
 *
 * @author addenda
 */
public final class Sha256Helper {

  private static final char[] HEX = "0123456789abcdef".toCharArray();

  private Sha256Helper() {
  }

  public static String sha256Hex(String content) {
    MessageDigest messageDigest;
    try {
      // MessageDigest 不是线程安全的，且没有可复用的无状态实现，所以每次新建
      messageDigest = MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      // 标准 JRE 一定支持 SHA-256
      throw new IllegalStateException("SHA-256 is not supported.", e);
    }

    // 32 字节的二进制摘要，不是可打印字符串，需要手工转成十六进制
    byte[] digest = messageDigest.digest(content.getBytes(StandardCharsets.UTF_8));

    // 1 字节 = 8 bit = 2 个十六进制位，所以 32 字节对应 64 个字符
    char[] chars = new char[digest.length * 2];
    for (int i = 0; i < digest.length; i++) {
      // byte 在 Java 里是有符号的（-128~127），0xA5 会存成 -91，
      // 直接转 int 会符号扩展成 0xFFFFFFA5；& 0xFF 只保留低 8 位，得到无符号值 0~255
      int b = digest[i] & 0xFF;
      // 高 4 位：右移 4 位后落在 0~15，查表得到高位的十六进制字符
      chars[i * 2] = HEX[b >>> 4];
      // 低 4 位：& 0x0F 保留低 4 位，查表得到低位的十六进制字符
      chars[i * 2 + 1] = HEX[b & 0x0F];
    }
    return new String(chars);
  }

}
