package cwydbdemo.service;

// 负责 flush 和查询 SSTable,磁盘刷写和查询

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;

public class SSTableManager {
    private final int MAX_LEVELS = 4; // 假设共4层 Level 0 ~ Level 3
    private final int LEVEL0_THRESHOLD = 4; // Level 0 超过 4 个文件就压缩
    private final Map<Integer, File> levelDirs = new HashMap<>();
    private final CompactionManager compactionManager;
    private final String baseDir;
    private final boolean enableCompression;

    // 索引缓存，避免重复加载索引
    private final Map<String, SSTableIndex> indexCache = new HashMap<>();

    public SSTableManager(String baseDir) throws IOException {
        this(baseDir, true); // 默认开启压缩
    }

    public SSTableManager(String baseDir, boolean enableCompression) throws IOException {
        this.baseDir = baseDir;
        this.compactionManager = new CompactionManager(this);
        this.enableCompression = enableCompression;
        // 创建多层目录
        for (int i = 0; i < MAX_LEVELS; i++) {
            File levelDir = new File(baseDir, "level" + i);
            if (!levelDir.exists())
                levelDir.mkdirs();
            levelDirs.put(i, levelDir);
        }
    }

    public List<File> getLevelFiles(int level) {
        File[] files = levelDirs.get(level).listFiles((d, name) -> name.endsWith(".sst"));
        return files != null ? Arrays.asList(files) : new ArrayList<>();
    }

    // 调用该方法时会写入指定层级
    public void writeToLevel(int level, Map<String, ValueWrapper> data) throws IOException {
        String fileName = "sst_" + System.currentTimeMillis() + (enableCompression ? ".sst.gz" : ".sst");
        File sstableFile = new File(levelDirs.get(level), fileName);
        try (BufferedWriter writer = enableCompression
                ? new BufferedWriter(
                        new OutputStreamWriter(new GZIPOutputStream(new FileOutputStream(sstableFile)), "UTF-8"))
                : new BufferedWriter(new OutputStreamWriter(new FileOutputStream(sstableFile), "UTF-8"))) {
            for (Map.Entry<String, ValueWrapper> entry : data.entrySet()) {
                try {
                    writer.write(entry.getKey() + "\t" + entry.getValue().toJson());
                    writer.newLine();
                } catch (Exception e) {
                    System.err.println("[SSTableManager] 写入 ValueWrapper.toJson() 失败: " + e.getMessage());
                }
            }
        }
        // 为新创建的SSTable文件构建索引
        SSTableIndex index = new SSTableIndex(sstableFile.getAbsolutePath(), enableCompression);
        index.buildIndex();
        indexCache.put(sstableFile.getAbsolutePath(), index);
        System.out.println("[SSTableManager] 为文件 " + fileName + " 构建索引，包含 " + index.getIndexSize() + " 个键");
    }

    // 更新 flush() 逻辑：flush 到 Level 0，并触发压缩
    public synchronized void flush(Map<String, ValueWrapper> data) throws IOException {
        writeToLevel(0, data);

        // 触发 Level 0 的 Compaction
        if (getLevelFiles(0).size() >= LEVEL0_THRESHOLD) {
            compactionManager.compact(0);
        }
    }

    // 读取数据（可根据实际层级查找）
    public String read(String key) throws IOException {
        // 1. 从 Level 0 开始查找，Level 0 文件需要倒序
        String result = readFromLevel(0, key);
        if (result != null) {
            return result;
        }

        // 2. 遍历其他所有层级
        for (int i = 1; i < MAX_LEVELS; i++) {
            result = readFromLevel(i, key);
            if (result != null) {
                return result;
            }
        }
        return null; // 所有层级都找不到
    }

    private String readFromLevel(int level, String key) throws IOException {
        List<File> files = getLevelFiles(level);

        // Level 0 文件需要按时间戳倒序排列
        if (level == 0) {
            files.sort(Comparator.comparing(File::getName).reversed());
        }

        for (File file : files) {
            String result = readFromFileWithIndex(file, key);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    /**
     * 使用索引+二分查找+布隆过滤器从单个SSTable文件中读取数据
     */
    private String readFromFileWithIndex(File file, String key) throws IOException {
        String filePath = file.getAbsolutePath();

        // 获取或创建索引
        SSTableIndex index = indexCache.get(filePath);
        if (index == null) {
            index = new SSTableIndex(filePath, enableCompression);
            if (index.indexExists()) {
                index.loadIndex();
            } else {
                index.buildIndex();
            }
            indexCache.put(filePath, index);
        }

        // 使用布隆过滤器+稀疏索引定位key
        Long offset = index.findKeyOffset(key);
        if (offset == null) {
            return null; // 未找到
        }

        // 根据偏移量读取数据（不再调用index.readLineAtOffset）
        try (RandomAccessFile raf = new RandomAccessFile(filePath, "r")) {
            raf.seek(offset);
            String line = raf.readLine();
            if (line != null) {
                String[] parts = line.split("\t", 2);
                if (parts.length == 2 && parts[0].equals(key)) {
                    return parts[1]; // 返回JSON值
                }
            }
        }
        return null;
    }

    /**
     * 清理指定文件的索引缓存
     */
    public void clearIndexCache(String filePath) {
        indexCache.remove(filePath);
    }

    /**
     * 清理所有索引缓存
     */
    public void clearAllIndexCache() {
        indexCache.clear();
    }

    public int getMaxLevels() {
        return MAX_LEVELS;
    }
}
