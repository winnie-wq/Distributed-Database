package cwydbdemo.service;
// 管理 Active/Immutable 表切换

// 支持多级 MemTable（多个只读 MemTable 排队 flush）

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

public class MemTableManager {
    private final WalManager walManager;
    private final SSTableManager sstableManager;

    private MemTable activeMemTable = new MemTable(); // 可写
    private final Queue<MemTable> immutableMemTables = new ConcurrentLinkedQueue<>(); // 多级只读队列
    private static final int FLUSH_THRESHOLD = 1000; // 条目数阈值

    public MemTableManager(WalManager walManager, SSTableManager sstableManager) throws IOException {
        this.walManager = walManager;
        this.sstableManager = sstableManager;

        // WAL 恢复逻辑
        Map<String, ValueWrapper> recovered = walManager.recover();
        for (Map.Entry<String, ValueWrapper> entry : recovered.entrySet()) {
            activeMemTable.put(entry.getKey(), entry.getValue());
        }
        System.out.println("[Recovery] 从 WAL 恢复了 " + recovered.size() + " 条记录");
    }

    public synchronized void write(String key, ValueWrapper value) throws IOException {
        walManager.append(key, value);
        activeMemTable.put(key, value);

        if (activeMemTable.size() >= FLUSH_THRESHOLD) {
            rotateMemTable();
        }
    }

    // 切换 MemTable，将满的active放入队列，创建新active，并异步flush队列
    private void rotateMemTable() {
        immutableMemTables.add(activeMemTable);
        activeMemTable = new MemTable();
        flushAsync();
    }

    // 异步flush队列中的所有immutable MemTable
    private void flushAsync() {
        new Thread(() -> {
            while (!immutableMemTables.isEmpty()) {
                MemTable toFlush = immutableMemTables.poll();
                if (toFlush != null) {
                    try {
                        System.out.println("[Flush] 写入磁盘 SSTable...");
                        sstableManager.flush(toFlush.getAll());
                        walManager.rotate(); // 清除 WAL 日志
                        System.out.println("[Flush] 完成");
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }
            }
        }).start();
    }

    public ValueWrapper read(String key) throws IOException {
        // 先查active
        ValueWrapper result = activeMemTable.get(key);
        if (result != null)
            return result;
        // 再查所有immutable
        for (MemTable mem : immutableMemTables) {
            result = mem.get(key);
            if (result != null)
                return result;
        }
        // 最后查磁盘
        String json = sstableManager.read(key);
        if (json != null) {
            try {
                return ValueWrapper.fromJson(json);
            } catch (Exception e) {
                System.err.println("[MemTableManager] 解析 ValueWrapper 错误: " + e.getMessage());
                return null;
            }
        }
        return null;
    }

    public MemTable getActiveMemTable() {
        return activeMemTable;
    }
}
