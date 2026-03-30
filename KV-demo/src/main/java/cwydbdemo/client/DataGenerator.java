package cwydbdemo.client;

import cwydbdemo.api.Request;
import cwydbdemo.api.Response;

public class DataGenerator {

  public static void main(String[] args) {
    // 连接到集群的任意一个节点即可，这里以 8888 为例
    String host = "localhost";
    int port = 8888;
    int count = 1000; // 生成1000条数据

    System.out.println("数据生成器已启动，将连接到 " + host + ":" + port);
    System.out.println("准备生成 " + count + " 条 PUT 请求...");

    SimpleClient client = new SimpleClient();

    long startTime = System.currentTimeMillis();

    for (int i = 0; i < count; i++) {
      String key = "user" + i;
      // 创建一个简单的 JSON value
      String value = "{\"type\":\"string\",\"value\":\"auto_generated_data_" + i + "\"}";

      Request req = new Request("PUT", key, value);

      // 使用支持重定向的发送方法
      Response resp = client.sendWithRedirect(req, host, port);

      if (i % 100 == 0) { // 每100条打印一次进度
        System.out.println("已发送 " + (i + 1) + " 条请求...");
      }

      if (resp == null || !"OK".equalsIgnoreCase(resp.getMessage())) {
        System.err.println("在发送第 " + i + " 条数据时出错，响应: " + (resp != null ? resp.getMessage() : "null"));
        break; // 如果出错则中断
      }
    }

    long endTime = System.currentTimeMillis();
    System.out.println("==================================================");
    System.out.println("数据生成完毕！");
    System.out.println("共发送 " + count + " 条请求，耗时 " + (endTime - startTime) + " 毫秒。");
    System.out.println("请检查你的服务端节点的控制台输出，应该能看到 Flush 相关的日志。");
    System.out.println("同时，data/sstable/level0/ 目录下应该已经生成了新的 .sst 文件。");
  }
}