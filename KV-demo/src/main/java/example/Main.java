package example;

import cwydbdemo.service.WalManager;
import cwydbdemo.service.SSTableManager;
import cwydbdemo.service.MemTableManager;
import cwydbdemo.service.ValueWrapper;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.HashMap;

public class Main {
    public static void main(String[] args) throws IOException {
        WalManager walManager = new WalManager();
        SSTableManager sstableManager = new SSTableManager("data/sstable");
        MemTableManager memTableManager = new MemTableManager(walManager, sstableManager);

        // 示例写入
        memTableManager.write("name", ValueWrapper.fromString("Alice"));

        List<String> lList = new ArrayList<>();
        lList.add("a");
        lList.add("b");
        lList.add("c");
        memTableManager.write("list", ValueWrapper.fromList(lList));

        Map<String, String> mMap = new HashMap<>();
        mMap.put("k1", "v1");
        memTableManager.write("map", ValueWrapper.fromMap(mMap));

        // 示例读取
        System.out.println(memTableManager.read("map"));
    }
}
