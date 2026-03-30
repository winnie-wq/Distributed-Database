package cwydbdemo.service;

import java.io.Serializable;
import java.util.BitSet;

/**
 * 简单布隆过滤器实现
 */
public class BloomFilter implements Serializable {
  private static final long serialVersionUID = 1L;
  private final int size;
  private final int hashCount;
  private final BitSet bitSet;

  public BloomFilter(int size, int hashCount) {
    this.size = size;
    this.hashCount = hashCount;
    this.bitSet = new BitSet(size);
  }

  public void add(String key) {
    if (key == null) {
      return;
    }
    for (int i = 0; i < hashCount; i++) {
      int hash = hash(key, i);
      bitSet.set(Math.abs(hash % size));
    }
  }

  public boolean mightContain(String key) {
    if (key == null) {
      return false;
    }
    for (int i = 0; i < hashCount; i++) {
      int hash = hash(key, i);
      if (!bitSet.get(Math.abs(hash % size))) {
        return false;
      }
    }
    return true;
  }

  private int hash(String key, int seed) {
    if (key == null) {
      return 0;
    }
    int h = key.hashCode() ^ (seed * 0x5bd1e995);
    return h ^ (h >>> 16);
  }
}