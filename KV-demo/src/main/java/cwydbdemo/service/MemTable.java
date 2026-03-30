package cwydbdemo.service;
// 跳表结构的 Active MemTable

import java.util.concurrent.ConcurrentSkipListMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.HashMap;

/**
 * MemTable 是内存中的数据结构，用于存储最近的写入。
 * 现在使用 ConcurrentSkipListMap，支持有序遍历和范围查询。
 */
public class MemTable {
    private final ConcurrentSkipListMap<String, ValueWrapper> map = new ConcurrentSkipListMap<>();

    /**
     * 向 MemTable 中插入或更新一个键值对。
     * 
     * @param key   键
     * @param value 值
     */
    public void put(String key, ValueWrapper value) {
        map.put(key, value);
    }

    /**
     * 从 MemTable 中获取一个键对应的值。
     * 这是一个 O(logN) 的跳表查找操作。
     * 
     * @param key 键
     * @return 如果找到则返回值包装器，否则返回 null。
     */
    public ValueWrapper get(String key) {
        return map.get(key);
    }

    /**
     * 获取 MemTable 中存储的键值对的数量。
     * 
     * @return 条目数
     */
    public int size() {
        return map.size();
    }

    /**
     * 获取 MemTable 中所有数据的快照。
     * 
     * @return 包含所有数据的 Map
     */
    public Map<String, ValueWrapper> getAll() {
        return new HashMap<>(map); // 返回一个副本以防止外部修改
    }

    /**
     * 范围查询，返回key在[fromKey, toKey)区间的数据（左闭右开）
     */
    public Map<String, ValueWrapper> rangeQuery(String fromKey, String toKey) {
        return new HashMap<>(map.subMap(fromKey, toKey));
    }

    /**
     * 获取有序的所有key集合
     */
    public Iterable<String> keys() {
        return map.keySet();
    }
}
