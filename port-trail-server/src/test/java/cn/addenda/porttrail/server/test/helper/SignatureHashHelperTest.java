package cn.addenda.porttrail.server.test.helper;

import cn.addenda.porttrail.server.helper.SignatureHashHelper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class SignatureHashHelperTest {

  private static String hash(String method, String uri, String queryString) {
    return SignatureHashHelper.servletRequestSignature(
            "SYS", "svc", "sit", "HTTP/1.1", "http", method, uri, queryString);
  }

  @Test
  void testSameInputSameHash() {
    String first = hash("GET", "/a/b", "id=1");
    String second = hash("GET", "/a/b", "id=1");

    Assertions.assertEquals(first, second);
    Assertions.assertEquals(64, first.length());
    Assertions.assertTrue(first.matches("[0-9a-f]{64}"));
  }

  @Test
  void testAnyFieldChangesHash() {
    String base = hash("GET", "/a/b", "id=1");

    Assertions.assertNotEquals(base, hash("POST", "/a/b", "id=1"));
    Assertions.assertNotEquals(base, hash("GET", "/a/c", "id=1"));
    Assertions.assertNotEquals(base, hash("GET", "/a/b", "id=2"));
  }

  @Test
  void testNullAndEmptyQueryStringAreSame() {
    // 没有 query string 和 query string 为空串，语义一致，按同一个 key 处理
    Assertions.assertEquals(hash("GET", "/a/b", null), hash("GET", "/a/b", ""));
  }

  @Test
  void testRedisSignatureUsesCommandFields() {
    String base = SignatureHashHelper.redisExecutionSignature("SYS", "svc", "sit", "GET", "key");

    Assertions.assertEquals(base, SignatureHashHelper.redisExecutionSignature("SYS", "svc", "sit", "GET", "key"));
    Assertions.assertNotEquals(base, SignatureHashHelper.redisExecutionSignature("SYS", "svc", "sit", "SET", "key"));
    Assertions.assertNotEquals(base, SignatureHashHelper.redisExecutionSignature("SYS", "svc", "sit", "GET", "key2"));
  }

  @Test
  void testHttpClientSignatureUsesClientFields() {
    String base = SignatureHashHelper.httpClientRequestSignature(
            "SYS", "svc", "sit", "client", "HTTP/1.1", "http", "GET", "/a", null);

    Assertions.assertEquals(base, SignatureHashHelper.httpClientRequestSignature(
            "SYS", "svc", "sit", "client", "HTTP/1.1", "http", "GET", "/a", null));
    Assertions.assertNotEquals(base, SignatureHashHelper.httpClientRequestSignature(
            "SYS", "svc", "sit", "other-client", "HTTP/1.1", "http", "GET", "/a", null));
    Assertions.assertNotEquals(base, SignatureHashHelper.httpClientRequestSignature(
            "SYS", "svc", "sit", "client", "HTTP/1.1", "http", "POST", "/a", null));
  }

  @Test
  void testSeparatorPreventsFieldCollision() {
    // 如果直接用 '|' 拼接，"a|b"+"c" 和 "a"+"b|c" 会撞成同一个串
    String first = SignatureHashHelper.servletRequestSignature(
            "SYS", "svc", "sit", "HTTP/1.1", "http", "GET", "a|b", "c");
    String second = SignatureHashHelper.servletRequestSignature(
            "SYS", "svc", "sit", "HTTP/1.1", "http", "GET", "a", "b|c");

    Assertions.assertNotEquals(first, second);
  }

}
