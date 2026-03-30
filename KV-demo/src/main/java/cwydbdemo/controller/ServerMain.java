package cwydbdemo.controller;

//启动类
//主服务器入口
import cwydbdemo.core.ClusterManager;
import cwydbdemo.model.NodeInfo;
import cwydbdemo.service.MemTableManager;
import cwydbdemo.service.SSTableManager;
import cwydbdemo.service.WalManager;
import cwydbdemo.util.ConfigLoader;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Scanner;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ServerMain {
    public static void main(String[] args) {
        // 支持命令行参数或交互输入选择端口
        String configFile = null;
        if (args.length > 0) {
            configFile = args[0];
        } else {
            Scanner scanner = new Scanner(System.in);
            System.out.print("请输入端口号（如8888）: ");
            String port = scanner.nextLine().trim();
            configFile = "src/main/resources/config/config-" + port + ".properties";
        }
        System.setProperty("config.file", configFile);

        try {
            // 1. 加载配置
            String host = ConfigLoader.get("node.host");
            int port = ConfigLoader.getInt("node.port");
            boolean isMaster = ConfigLoader.get("node.role").equalsIgnoreCase("master");

            NodeInfo localNode = new NodeInfo(host, port, isMaster);
            ClusterManager clusterManager = new ClusterManager(localNode);

            // 2. 注册其他节点
            String otherNodesStr = ConfigLoader.get("cluster.nodes");
            if (otherNodesStr != null && !otherNodesStr.trim().isEmpty()) {
                String[] parts = otherNodesStr.split(",");
                for (String part : parts) {
                    String[] hp = part.trim().split(":");
                    if (hp.length == 2 && !(hp[0].equals(host) && Integer.parseInt(hp[1]) == port)) {
                        clusterManager.registerNode(new NodeInfo(hp[0], Integer.parseInt(hp[1]), true));
                    }
                }
            }

            // 3. 初始化槽分配、健康检查
            clusterManager.initSlots();
            clusterManager.gossipHealthCheck();

            // 4. 启动 WAL + SSTable + MemTable 管理
            WalManager walManager = new WalManager();
            SSTableManager sstableManager = new SSTableManager("data/sstable");
            MemTableManager memTableManager = new MemTableManager(walManager, sstableManager);

            // 5. 启动服务监听
            ServerSocket serverSocket = new ServerSocket(port);
            System.out.println("[Server] 启动成功，监听端口 " + port);

            // ========== 线程池优化 =============
            int poolSize = 16; // 可根据实际情况调整
            ExecutorService executor = Executors.newFixedThreadPool(poolSize);
            // ===================================

            // 并发处理客户端连接的核心代码
            // ========================================================
            while (true) {
                // 主线程在这里阻塞，等待新的客户端连接
                Socket clientSocket = serverSocket.accept();
                // 用线程池处理连接
                executor.submit(new ClientHandler(clientSocket, memTableManager, clusterManager));
            }
            // ========================================================

        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
