package cwydbdemo.service;

// 提供 SSTable 查询功能（按需加载）,按行搜索（可加入稀疏索引优化）
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

public class SSTableReader {
    private final Path baseDir;

    public SSTableReader(Path baseDir) {
        this.baseDir = baseDir;
    }

    public ValueWrapper get(String key) throws IOException {
        // 简单实现：线性扫描所有 SSTable 文件（可优化为索引+二分）
        List<Path> sstables = listSSTablesSorted();

        for (Path sstable : sstables) {
            try (BufferedReader reader = Files.newBufferedReader(sstable)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String[] parts = line.split(":", 2);
                    if (parts.length == 2 && parts[0].equals(key)) {
                        try {
                            return ValueWrapper.fromJson(parts[1]);
                        } catch (Exception e) {
                            System.err.println("[SSTableReader] 解析 ValueWrapper 错误: " + e.getMessage());
                            return null;
                        }
                    }
                }
            }
        }
        return null;
    }

    private List<Path> listSSTablesSorted() throws IOException {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(baseDir, "sstable_*.txt")) {
            List<Path> files = new ArrayList<>();
            for (Path path : stream) {
                files.add(path);
            }
            files.sort(Comparator.comparing(Path::getFileName));
            return files;
        }
    }

    // 读取指定 SSTable 文件中所有键值对，返回为 Map
    public static Map<String, ValueWrapper> readAll(File sstableFile) throws IOException {
        Map<String, ValueWrapper> data = new HashMap<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new GZIPInputStream(new FileInputStream(sstableFile)), "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int tabIndex = line.indexOf('\t');
                if (tabIndex == -1)
                    continue; // 跳过非法行
                String key = line.substring(0, tabIndex);
                String json = line.substring(tabIndex + 1);
                try {
                    ValueWrapper value = ValueWrapper.fromJson(json);
                    data.put(key, value);
                } catch (Exception e) {
                    System.err.println("[SSTableReader] 解析 ValueWrapper 错误: " + e.getMessage());
                }
            }
        }
        return data;
    }

    // 如果你需要读取指定 key，也可以扩展如下：
    public static ValueWrapper readByKey(File sstableFile, String targetKey) throws IOException {
        try (BufferedReader reader = new BufferedReader(new FileReader(sstableFile))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int tabIndex = line.indexOf('\t');
                if (tabIndex == -1)
                    continue;

                String key = line.substring(0, tabIndex);
                if (key.equals(targetKey)) {
                    String json = line.substring(tabIndex + 1);
                    try {
                        return ValueWrapper.fromJson(json);
                    } catch (Exception e) {
                        System.err.println("[SSTableReader] 解析 ValueWrapper 错误: " + e.getMessage());
                        return null;
                    }
                }
            }
        }
        return null;
    }

    /**
     * 读取指定SSTable文件的有序迭代器（按key排序，适合多路归并）
     */
    public static Iterator<Map.Entry<String, ValueWrapper>> readIterator(File sstableFile) throws IOException {
        TreeMap<String, ValueWrapper> data = new TreeMap<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new GZIPInputStream(new FileInputStream(sstableFile)), "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int tabIndex = line.indexOf('\t');
                if (tabIndex == -1)
                    continue;
                String key = line.substring(0, tabIndex);
                String json = line.substring(tabIndex + 1);
                try {
                    ValueWrapper value = ValueWrapper.fromJson(json);
                    data.put(key, value);
                } catch (Exception e) {
                    System.err.println("[SSTableReader] 解析 ValueWrapper 错误: " + e.getMessage());
                }
            }
        }
        return data.entrySet().iterator();
    }
}
