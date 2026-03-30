package cwydbdemo.controller;

import cwydbdemo.core.ClusterManager;
import cwydbdemo.model.NodeInfo;
import cwydbdemo.service.MemTableManager;
import cwydbdemo.service.SSTableManager;
import cwydbdemo.service.WalManager;
import cwydbdemo.util.ConfigLoader;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class ClusterServerMain {

    public static void main(String[] args) {
        try {
            // ========== 1. 加载节点配置 ==========
            String host = ConfigLoader.get("node.host");
            int port = ConfigLoader.getInt("node.port");
            boolean isMaster = ConfigLoader.get("node.role").equalsIgnoreCase("master");

            NodeInfo localNode = new NodeInfo(host, port, isMaster);

            // ========== 2. 初始化 ClusterManager ==========
            ClusterManager clusterManager = new ClusterManager(localNode);

            // 注册其他节点（包括主从）
            String[] others = ConfigLoader.get("cluster.nodes").split(",");
            for (String node : others) {
                String[] hp = node.trim().split(":");
                if (!(hp[0].equals(host) && Integer.parseInt(hp[1]) == port)) {
                    NodeInfo otherNode = new NodeInfo(hp[0], Integer.parseInt(hp[1]), true); // 初始默认当作主节点注册
                    clusterManager.registerNode(otherNode);
                }
            }

            // ========== 4. 启动数据存储相关组件 ==========
            WalManager walManager = new WalManager();
            SSTableManager sstableManager = new SSTableManager("data/sstable");
            MemTableManager memTableManager = new MemTableManager(walManager, sstableManager);

            // ========== 3. 主从逻辑启动 ==========
            if (isMaster) {
                // 主节点：初始化哈希槽 + 启动 Gossip
                clusterManager.initSlots();
                clusterManager.gossipHealthCheck();
                System.out.println("[Cluster] 当前节点为主节点，槽初始化完成。");
            } else {
                // 从节点：无需分配槽，只监听主节点状态变化
                clusterManager.startSlaveSync(memTableManager); // 实现从节点数据同步功能
                System.out.println("[Cluster] 当前节点为从节点，等待主节点同步。");
            }

            // ========== 5. 启动服务监听 ==========
            ServerSocket serverSocket = new ServerSocket(port);
            System.out.println("[Cluster] 启动成功，监听端口 " + port + "，等待客户端连接...");

            while (true) {
                Socket clientSocket = serverSocket.accept();
                new Thread(new ClientHandler(clientSocket, memTableManager, clusterManager)).start();
            }

        } catch (IOException e) {
            System.err.println("[ClusterServer] 启动失败：" + e.getMessage());
            e.printStackTrace();
        }
    }
}
