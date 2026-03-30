package cwydbdemo.service;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;
import java.util.zip.GZIPInputStream;

/**
 * SSTable索引管理器，实现稀疏索引和二分查找，并集成布隆过滤器
 * 每个SSTable文件对应一个索引文件(.idx)，存储稀疏key和文件偏移量的映射，以及布隆过滤器
 */
public class SSTableIndex {
  private final Map<String, Long> sparseKeyToOffset = new TreeMap<>(); // 稀疏索引
  private final List<String> sortedSparseKeys = new ArrayList<>();
  private final String indexFilePath;
  private final String dataFilePath;
  private BloomFilter bloomFilter;
  private static final int SPARSE_STEP = 100; // 每隔多少条记录一次稀疏索引
  private static final int BLOOM_SIZE = 1 << 18; // 约26万bit
  private static final int BLOOM_HASHES = 6;
  private final boolean enableCompression;

  public SSTableIndex(String dataFilePath, boolean enableCompression) {
    this.dataFilePath = dataFilePath;
    this.indexFilePath = dataFilePath + (enableCompression ? ".idx.gz" : ".idx");
    this.bloomFilter = new BloomFilter(BLOOM_SIZE, BLOOM_HASHES);
    this.enableCompression = enableCompression;
  }

  /**
   * 为SSTable文件构建稀疏索引和布隆过滤器
   */
  public void buildIndex() throws IOException {
    sparseKeyToOffset.clear();
    sortedSparseKeys.clear();
    bloomFilter = new BloomFilter(BLOOM_SIZE, BLOOM_HASHES);

    try (BufferedReader reader = new BufferedReader(new FileReader(dataFilePath))) {
      String line;
      long offset = 0;
      int count = 0;
      while ((line = reader.readLine()) != null) {
        String[] parts = line.split("\t", 2);
        if (parts.length == 2) {
          String key = parts[0];
          bloomFilter.add(key);
          if (count % SPARSE_STEP == 0) {
            sparseKeyToOffset.put(key, offset);
            sortedSparseKeys.add(key);
          }
          count++;
        }
        offset += line.length() + 1; // +1 for newline
      }
    }
    saveIndex();
  }

  /**
   * 保存稀疏索引和布隆过滤器到文件
   */
  private void saveIndex() throws IOException {
    try (ObjectOutputStream oos = enableCompression
        ? new ObjectOutputStream(new GZIPOutputStream(new FileOutputStream(indexFilePath)))
        : new ObjectOutputStream(new FileOutputStream(indexFilePath))) {
      oos.writeObject(sparseKeyToOffset);
      oos.writeObject(sortedSparseKeys);
      oos.writeObject(bloomFilter);
    }
  }

  /**
   * 从文件加载稀疏索引和布隆过滤器
   */
  public void loadIndex() throws IOException {
    sparseKeyToOffset.clear();
    sortedSparseKeys.clear();
    File indexFile = new File(indexFilePath);
    if (!indexFile.exists()) {
      buildIndex();
      return;
    }
    try (ObjectInputStream ois = enableCompression
        ? new ObjectInputStream(new GZIPInputStream(new FileInputStream(indexFile)))
        : new ObjectInputStream(new FileInputStream(indexFile))) {
      Map<String, Long> loadedMap = (Map<String, Long>) ois.readObject();
      List<String> loadedList = (List<String>) ois.readObject();
      BloomFilter loadedBloom = (BloomFilter) ois.readObject();
      sparseKeyToOffset.putAll(loadedMap);
      sortedSparseKeys.addAll(loadedList);
      this.bloomFilter = loadedBloom;
    } catch (ClassNotFoundException e) {
      throw new IOException("索引文件反序列化失败: " + e.getMessage(), e);
    }
  }

  /**
   * 先用布隆过滤器判断key是否可能存在，再用稀疏索引定位范围，最后顺序扫描
   */
  public Long findKeyOffset(String targetKey) throws IOException {
    if (!bloomFilter.mightContain(targetKey)) {
      return null;
    }
    // 1. 用稀疏索引二分查找定位范围
    int left = 0, right = sortedSparseKeys.size() - 1;
    while (left <= right) {
      int mid = left + (right - left) / 2;
      String midKey = sortedSparseKeys.get(mid);
      int cmp = targetKey.compareTo(midKey);
      if (cmp == 0) {
        return sparseKeyToOffset.get(midKey);
      } else if (cmp < 0) {
        right = mid - 1;
      } else {
        left = mid + 1;
      }
    }
    // 2. 找到小于等于targetKey的最大key，作为扫描起点
    int scanStart = Math.max(0, right);
    long offset = sparseKeyToOffset.get(sortedSparseKeys.get(scanStart));
    // 3. 顺序扫描数据文件，直到找到目标key或超过下一个稀疏key
    try (RandomAccessFile raf = new RandomAccessFile(dataFilePath, "r")) {
      raf.seek(offset);
      String line;
      while ((line = raf.readLine()) != null) {
        String[] parts = line.split("\t", 2);
        if (parts.length == 2) {
          String key = parts[0];
          if (key.equals(targetKey)) {
            return raf.getFilePointer() - line.length() - 1; // 当前行起始偏移
          }
          // 如果扫描到下一个稀疏key，提前结束
          if (scanStart + 1 < sortedSparseKeys.size() && key.equals(sortedSparseKeys.get(scanStart + 1))) {
            break;
          }
        }
      }
    }
    return null;
  }

  /**
   * 检查索引是否存在
   */
  public boolean indexExists() {
    return new File(indexFilePath).exists();
  }

  /**
   * 获取稀疏索引大小
   */
  public int getIndexSize() {
    return sortedSparseKeys.size();
  }
}