package example;

import java.util.LinkedList;

/**
 * 哈希查找实现演示
 * 展示哈希表的基本原理和实现
 */
public class HashTableDemo<K, V> {
  private static final int DEFAULT_CAPACITY = 16;
  private static final double LOAD_FACTOR = 0.75;

  private LinkedList<Entry<K, V>>[] table;
  private int size;
  private int capacity;

  @SuppressWarnings("unchecked")
  public HashTableDemo() {
    this.capacity = DEFAULT_CAPACITY;
    this.table = new LinkedList[capacity];
    for (int i = 0; i < capacity; i++) {
      table[i] = new LinkedList<>();
    }
  }

  /**
   * 哈希函数：将key转换为数组索引
   */
  private int hash(K key) {
    if (key == null)
      return 0;

    // 使用key的hashCode，然后取模确保在数组范围内
    int hashCode = key.hashCode();
    return Math.abs(hashCode) % capacity;
  }

  /**
   * 插入键值对
   */
  public void put(K key, V value) {
    if (key == null)
      return;

    int index = hash(key);
    LinkedList<Entry<K, V>> bucket = table[index];

    // 检查是否已存在相同的key
    for (Entry<K, V> entry : bucket) {
      if (entry.key.equals(key)) {
        entry.value = value; // 更新值
        return;
      }
    }

    // 添加新的键值对
    bucket.add(new Entry<>(key, value));
    size++;

    // 检查是否需要扩容
    if ((double) size / capacity >= LOAD_FACTOR) {
      resize();
    }
  }

  /**
   * 哈希查找：根据key查找value
   * 时间复杂度：平均O(1)，最坏O(n)
   */
  public V get(K key) {
    if (key == null)
      return null;

    int index = hash(key);
    LinkedList<Entry<K, V>> bucket = table[index];

    // 在对应的桶中查找
    for (Entry<K, V> entry : bucket) {
      if (entry.key.equals(key)) {
        return entry.value; // 找到匹配的key
      }
    }

    return null; // 未找到
  }

  /**
   * 删除键值对
   */
  public V remove(K key) {
    if (key == null)
      return null;

    int index = hash(key);
    LinkedList<Entry<K, V>> bucket = table[index];

    for (int i = 0; i < bucket.size(); i++) {
      Entry<K, V> entry = bucket.get(i);
      if (entry.key.equals(key)) {
        bucket.remove(i);
        size--;
        return entry.value;
      }
    }

    return null;
  }

  /**
   * 扩容：当负载因子过高时重新分配
   */
  @SuppressWarnings("unchecked")
  private void resize() {
    capacity *= 2;
    LinkedList<Entry<K, V>>[] oldTable = table;
    table = new LinkedList[capacity];

    // 重新初始化新表
    for (int i = 0; i < capacity; i++) {
      table[i] = new LinkedList<>();
    }

    // 重新插入所有元素
    size = 0;
    for (LinkedList<Entry<K, V>> bucket : oldTable) {
      for (Entry<K, V> entry : bucket) {
        put(entry.key, entry.value);
      }
    }
  }

  /**
   * 获取大小
   */
  public int size() {
    return size;
  }

  /**
   * 检查是否为空
   */
  public boolean isEmpty() {
    return size == 0;
  }

  /**
   * 键值对内部类
   */
  private static class Entry<K, V> {
    K key;
    V value;

    Entry(K key, V value) {
      this.key = key;
      this.value = value;
    }
  }

  /**
   * 演示哈希查找的使用
   */
  public static void main(String[] args) {
    System.out.println("=== 哈希查找实现演示 ===");

    HashTableDemo<String, String> hashTable = new HashTableDemo<>();

    // 插入数据
    hashTable.put("user1", "Alice");
    hashTable.put("user2", "Bob");
    hashTable.put("user3", "Charlie");
    hashTable.put("user4", "David");

    System.out.println("插入完成，当前大小: " + hashTable.size());

    // 哈希查找演示
    System.out.println("\n=== 哈希查找演示 ===");

    String[] keys = { "user1", "user2", "user3", "user4", "user5" };
    for (String key : keys) {
      long startTime = System.nanoTime();
      String value = hashTable.get(key);
      long endTime = System.nanoTime();

      System.out.printf("查找 key='%s': %s (耗时: %d 纳秒)%n",
          key, value != null ? "找到值 '" + value + "'" : "未找到",
          endTime - startTime);
    }

    // 性能对比
    System.out.println("\n=== 性能对比 ===");
    System.out.println("哈希查找 vs 线性查找");

    // 准备大量数据
    for (int i = 5; i <= 1000; i++) {
      hashTable.put("user" + i, "User" + i);
    }

    // 测试哈希查找性能
    long hashStart = System.nanoTime();
    for (int i = 1; i <= 100; i++) {
      hashTable.get("user" + (i * 10));
    }
    long hashEnd = System.nanoTime();

    System.out.printf("哈希查找100次耗时: %d 纳秒%n", hashEnd - hashStart);
    System.out.printf("平均每次查找: %.2f 纳秒%n", (double) (hashEnd - hashStart) / 100);

    System.out.println("\n哈希查找的优势:");
    System.out.println("1. 平均时间复杂度: O(1)");
    System.out.println("2. 直接通过哈希值定位，无需遍历");
    System.out.println("3. 适合频繁查找的场景");
    System.out.println("4. 内存使用效率高");
  }
}