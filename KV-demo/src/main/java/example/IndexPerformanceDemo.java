package example;

import cwydbdemo.service.SSTableIndex;
import java.io.*;
import java.util.*;

/**
 * 演示SSTableIndex的性能提升
 */
public class IndexPerformanceDemo {
  private static final int DATA_SIZE = 50000;
  private static final int SEARCH_COUNT = 1000;

  public static void main(String[] args) throws IOException {
    System.out.println("=== SSTableIndex 性能演示 ===");
    System.out.println("数据量: " + DATA_SIZE + " 条记录");
    System.out.println("查找次数: " + SEARCH_COUNT + " 次");
    System.out.println();

    // 创建测试文件
    File testFile = createTestFile();
    SSTableIndex index = new SSTableIndex(testFile.getAbsolutePath(), false);

    // 构建索引
    System.out.println("正在构建索引...");
    long startTime = System.currentTimeMillis();
    index.buildIndex();
    long buildTime = System.currentTimeMillis() - startTime;
    System.out.println("索引构建完成，耗时: " + buildTime + "ms");
    System.out.println("索引大小: " + index.getIndexSize() + " 个键");
    System.out.println();

    // 测试索引查找性能
    System.out.println("测试索引查找性能...");
    startTime = System.currentTimeMillis();
    for (int i = 0; i < SEARCH_COUNT; i++) {
      String key = String.format("key_%06d", i * 50);
      Long offset = index.findKeyOffset(key);
      if (offset != null) {
        String line = null;
        try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(testFile.getAbsolutePath(), "r")) {
          raf.seek(offset);
          line = raf.readLine();
        }
        // 验证数据正确性
        if (!line.startsWith(key + "\t")) {
          System.err.println("数据验证失败: " + key);
        }
      }
    }
    long indexTime = System.currentTimeMillis() - startTime;
    System.out.println("索引查找完成，耗时: " + indexTime + "ms");
    System.out.println("平均每次查找: " + (double) indexTime / SEARCH_COUNT + "ms");
    System.out.println();

    // 测试线性扫描性能
    System.out.println("测试线性扫描性能...");
    startTime = System.currentTimeMillis();
    for (int i = 0; i < SEARCH_COUNT; i++) {
      String targetKey = String.format("key_%06d", i * 50);
      try (BufferedReader reader = new BufferedReader(new FileReader(testFile))) {
        String line;
        while ((line = reader.readLine()) != null) {
          String[] parts = line.split("\t", 2);
          if (parts.length == 2 && parts[0].equals(targetKey)) {
            break;
          }
        }
      }
    }
    long linearTime = System.currentTimeMillis() - startTime;
    System.out.println("线性扫描完成，耗时: " + linearTime + "ms");
    System.out.println("平均每次查找: " + (double) linearTime / SEARCH_COUNT + "ms");
    System.out.println();

    // 性能对比
    System.out.println("=== 性能对比 ===");
    System.out.println("索引查找时间: " + indexTime + "ms");
    System.out.println("线性扫描时间: " + linearTime + "ms");
    double speedup = (double) linearTime / indexTime;
    System.out.println("性能提升: " + String.format("%.2f", speedup) + " 倍");
    System.out.println("索引查找比线性扫描快 " + String.format("%.1f", (speedup - 1) * 100) + "%");

    // 清理测试文件
    testFile.delete();
    new File(testFile.getAbsolutePath() + ".idx").delete();

    System.out.println();
    System.out.println("演示完成！");
  }

  private static File createTestFile() throws IOException {
    File testFile = File.createTempFile("performance_test_", ".sst");
    try (BufferedWriter writer = new BufferedWriter(new FileWriter(testFile))) {
      for (int i = 0; i < DATA_SIZE; i++) {
        String key = String.format("key_%06d", i);
        String value = String.format("{\"type\":\"string\",\"value\":\"value_%d\",\"timestamp\":%d,\"deleted\":false}",
            i, System.currentTimeMillis());
        writer.write(key + "\t" + value);
        writer.newLine();
      }
    }
    return testFile;
  }
}