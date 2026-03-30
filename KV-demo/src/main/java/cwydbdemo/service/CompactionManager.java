package cwydbdemo.service;
// 执行具体的合并逻辑（异步多路归并+递归+去除墓碑+多线程并发）

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CompactionManager {
    private final SSTableManager sstableManager;
    // 多线程并发压缩，线程数可根据实际情况调整
    private final ExecutorService compactionPool = Executors.newFixedThreadPool(2);

    public CompactionManager(SSTableManager sstableManager) {
        this.sstableManager = sstableManager;
    }

    // 异步触发合并
    public void compact(int level) {
        compactionPool.submit(() -> {
            try {
                compactSync(level);
            } catch (IOException e) {
                e.printStackTrace();
            }
        });
    }

    // 多路归并+递归+去除墓碑的同步合并实现
    private void compactSync(int level) throws IOException {
        if (level >= sstableManager.getMaxLevels() - 1) {
            // 已到最高层，不再向上合并
            return;
        }
        List<File> filesToCompact = sstableManager.getLevelFiles(level);
        if (filesToCompact.isEmpty())
            return;

        // 多路归并迭代器
        List<PeekingIterator> iterators = new ArrayList<>();
        for (File file : filesToCompact) {
            iterators.add(new PeekingIterator(SSTableReader.readIterator(file)));
        }
        PriorityQueue<PeekingIterator> pq = new PriorityQueue<>(Comparator.comparing(PeekingIterator::peekKey));
        for (PeekingIterator it : iterators) {
            if (it.hasNext())
                pq.add(it);
        }
        Map<String, ValueWrapper> mergedData = new LinkedHashMap<>();
        while (!pq.isEmpty()) {
            PeekingIterator minIt = pq.poll();
            String key = minIt.peekKey();
            ValueWrapper val = minIt.peekValue();
            // 合并同key的所有版本，取最新
            for (Iterator<PeekingIterator> it = pq.iterator(); it.hasNext();) {
                PeekingIterator other = it.next();
                if (other.peekKey().equals(key)) {
                    if (other.peekValue().getTimestamp() > val.getTimestamp()) {
                        val = other.peekValue();
                    }
                    other.next();
                    if (other.hasNext()) {
                        // 重新入队
                    } else {
                        it.remove();
                    }
                }
            }
            minIt.next();
            if (minIt.hasNext())
                pq.add(minIt);
            // 跳过墓碑
            if (!val.isDeleted()) {
                mergedData.put(key, val);
            }
        }

        // 写入下一层级
        sstableManager.writeToLevel(level + 1, mergedData);

        // 删除已合并的旧文件和对应的索引文件
        for (File file : filesToCompact) {
            if (!file.delete()) {
                System.err.println("[CompactionManager] 删除旧SSTable失败: " + file.getAbsolutePath());
            } else {
                File indexFile = new File(file.getAbsolutePath() + ".idx");
                if (indexFile.exists() && !indexFile.delete()) {
                    System.err.println("[CompactionManager] 删除索引文件失败: " + indexFile.getAbsolutePath());
                }
                sstableManager.clearIndexCache(file.getAbsolutePath());
            }
        }
        System.out.println("[CompactionManager] Level " + level + " 合并完成，写入 Level " + (level + 1));

        // 递归触发下一层合并
        if (sstableManager.getLevelFiles(level + 1).size() >= 4) {
            compact(level + 1);
        }
    }

    // 简单的带peek的迭代器
    private static class PeekingIterator implements Iterator<Map.Entry<String, ValueWrapper>> {
        private final Iterator<Map.Entry<String, ValueWrapper>> it;
        private Map.Entry<String, ValueWrapper> next;// 缓存下一个元素

        public PeekingIterator(Iterator<Map.Entry<String, ValueWrapper>> it) {
            this.it = it;
            if (it.hasNext())
                next = it.next();
        }// 预读第一个元素

        public boolean hasNext() {
            return next != null;
        }// 预读下一个元素

        public Map.Entry<String, ValueWrapper> next() {
            Map.Entry<String, ValueWrapper> res = next;
            next = it.hasNext() ? it.next() : null;
            return res;
        }

        public String peekKey() {
            return next.getKey();// 查看当前key而不移动指针
        }

        public ValueWrapper peekValue() {
            return next.getValue();// 查看当前value而不移动指针
        }
    }
}
