package cwydbdemo.service;
// 管理 WAL 写入和恢复

import java.io.*;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.*;

public class WalManager {
    private final String walFilePath = "data/wal.log";
    private File walFile = new File(walFilePath);
    private BufferedWriter writer;

    public WalManager() throws IOException {
        if (!walFile.getParentFile().exists()) {
            walFile.getParentFile().mkdirs();
        }
        writer = new BufferedWriter(new FileWriter(walFile, true));
    }

    public synchronized void append(String key, ValueWrapper value) throws IOException {
        try {
            // 将一条写操作追加到WAL日志，格式为 key\tvalueJson
            writer.write(key + "\t" + value.toJson());
            writer.newLine();
            writer.flush();// 立即落盘，保证持久性
        } catch (Exception e) {
            System.err.println("[WalManager] 写入 ValueWrapper.toJson() 失败: " + e.getMessage());
        }
    }

    /**
     * 实现正确的日志轮转，替代有缺陷的 clear()
     * 
     * @throws IOException
     */
    public synchronized void rotate() throws IOException {
        // 1. 关闭当前的 writer
        if (writer != null) {
            writer.close();
        }

        // 2. 删除旧的 WAL 文件
        if (walFile.exists()) {
            if (!walFile.delete()) {
                // 如果删除失败，可以尝试重命名为备份文件
                File backup = new File(walFilePath + ".bak." + System.currentTimeMillis());
                if (walFile.renameTo(backup)) {
                    System.err.println("删除 WAL 文件失败，已备份到: " + backup.getName());
                } else {
                    System.err.println("删除和备份 WAL 文件均失败！");
                }
            }
        }

        // 3. 创建一个全新的 WAL 文件和 writer
        this.walFile = new File(walFilePath);
        this.writer = new BufferedWriter(new FileWriter(this.walFile, true));
        System.out.println("[WalManager] 日志已轮转，旧日志已清除。");
    }

    /**
     * 从 WAL 日志恢复键值数据
     */
    public Map<String, ValueWrapper> recover() throws IOException {
        Map<String, ValueWrapper> recovered = new LinkedHashMap<>();
        if (!walFile.exists())
            return recovered;

        try (BufferedReader reader = new BufferedReader(new FileReader(walFile))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split("\t", 2);
                if (parts.length == 2) {
                    String key = parts[0];
                    try {
                        ValueWrapper value = ValueWrapper.fromJson(parts[1]);
                        recovered.put(key, value);
                    } catch (Exception e) {
                        System.err.println("[WalManager] 解析 ValueWrapper 错误: " + e.getMessage());
                    }
                }
            }
        }
        return recovered;
    }
}
