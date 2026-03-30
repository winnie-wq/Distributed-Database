package cwydbdemo.service;

import cwydbdemo.api.Request;
import cwydbdemo.api.Response;
import cwydbdemo.client.SimpleClient;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 这个测试类的目的是验证当 MemTable 写满后，数据能否成功刷写（flush）到 SSTable。
 * <p>
 * ！！！前置条件:
 * 1. 确保数据库集群（ServerMain 8888, 8889, ...）正在运行。
 * 2. 确保 MemTableManager 中的 FLUSH_THRESHOLD 设置为 1000。
 * </p>
 */
public class MemTableFlushTest {

  private final SimpleClient client = new SimpleClient();
  private final String host = "localhost";
  private final int port = 8888; // 连接到集群的任意一个节点
  private final int DATA_COUNT = 3500; // 插入3500条数据，会触发3次flush

  @Test
  public void testMemTableShouldFlushToSSTableWhenFull() {
    System.out.println("开始测试 MemTable 刷写到 SSTable...");
    System.out.println("将插入 " + DATA_COUNT + " 条数据，预计触发3次刷写。");

    long startTime = System.currentTimeMillis();

    for (int i = 0; i < DATA_COUNT; i++) {
      String key = "flush_test_user_" + i;
      String value = String.format("{\"type\":\"string\",\"value\":\"test_data_%d\"}", i);

      Request request = new Request("PUT", key, value);
      Response response = client.sendWithRedirect(request, host, port);

      // 断言确保每次写入都成功
      assertNotNull(response, "响应不应为 null, key: " + key);
      assertEquals("OK", response.getMessage(), "写入应返回 OK, key: " + key);

      if ((i + 1) % 500 == 0) {
        System.out.println("已成功插入 " + (i + 1) + " 条数据...");
      }
    }

    long endTime = System.currentTimeMillis();
    System.out.println("==============================================");
    System.out.println("所有 " + DATA_COUNT + " 条数据已插入完毕。");
    System.out.println("耗时: " + (endTime - startTime) + "ms");
    System.out.println("请检查服务端节点的控制台输出，应该能看到多次 '[Flush] ...' 日志。");
    System.out.println("同时，请检查 `data/sstable/level0/` 目录，应该生成了多个新的 .sst 文件。");
    System.out.println("==============================================");

    // 验证一条数据是否能被正确读回，这条数据理论上应该在某个 SSTable 文件里
    System.out.println("正在验证一条数据是否能从 SSTable 中读回...");
    String testKey = "flush_test_user_500";
    Request getRequest = new Request("GET", testKey, null);
    Response getResponse = client.sendWithRedirect(getRequest, host, port);

    assertNotNull(getResponse, "GET 请求的响应不应为 null, key: " + testKey);
    assertTrue(getResponse.isOk(), "GET 请求应该成功");

    // 验证返回的 JSON 是否包含原始数据
    String expectedValue = "test_data_500";
    assertTrue(getResponse.getMessage().contains(expectedValue), "返回的数据应包含 '" + expectedValue + "'");
    System.out.println("数据验证成功！" + testKey + " -> " + getResponse.getMessage());
  }
}