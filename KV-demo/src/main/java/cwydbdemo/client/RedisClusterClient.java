package cwydbdemo.client;
//正确支持 Redis Cluster 的 MOVED 重定向机制

import cwydbdemo.api.Protocol;
import cwydbdemo.api.Request;
import cwydbdemo.api.Response;
import cwydbdemo.util.ClusterHashUtil;

import java.io.*;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Redis集群客户端 - 支持自动重定向和槽位缓存
 * 
 * 主要功能：
 * 1. 自动计算key所属的哈希槽
 * 2. 缓存槽位到节点的映射关系
 * 3. 处理MOVED重定向响应
 * 4. 自动重试到正确的节点
 * 5. 连接复用，避免频繁创建连接
 * 
 * 工作流程：
 * 1. 根据key计算哈希槽
 * 2. 查找缓存的节点映射
 * 3. 发送请求到目标节点
 * 4. 处理MOVED重定向并更新缓存
 * 5. 重试到正确的节点
 */
public class RedisClusterClient {

    // 默认初始连接地址（集群中的任意一个节点）
    private String initHost;
    private int initPort;

    // 缓存的槽位 -> 主节点地址映射
    // 用于避免每次都查询槽位分配信息，提升性能
    private final Map<Integer, String> slotToNodeMap = new HashMap<>();

    // 连接池：缓存到各个节点的连接
    private final Map<String, Socket> connectionPool = new ConcurrentHashMap<>();
    private final Map<String, BufferedWriter> writerPool = new ConcurrentHashMap<>();
    private final Map<String, BufferedReader> readerPool = new ConcurrentHashMap<>();

    public RedisClusterClient(String host, int port) {
        this.initHost = host;
        this.initPort = port;
    }

    /**
     * 发送命令到集群
     * 
     * 集群路由逻辑：
     * 1. 使用CRC16算法计算key的哈希槽
     * 2. 查找缓存的槽位映射
     * 3. 如果缓存中没有，使用初始节点
     * 4. 发送请求并处理重定向
     * 
     * @param command 命令（GET/PUT/DEL）
     * @param key     键
     * @param value   值（PUT命令需要）
     * @return 服务器响应
     * @throws IOException 网络异常
     */
    public Response sendCommand(String command, String key, String value) throws IOException {
        // 计算key所属的哈希槽
        int slot = ClusterHashUtil.getSlot(key);

        // 查找缓存的节点地址，如果没有则使用初始节点
        String address = slotToNodeMap.getOrDefault(slot, initHost + ":" + initPort);
        String[] parts = address.split(":");
        String host = parts[0];
        int port = Integer.parseInt(parts[1]);

        System.out.println("[DEBUG] Key: " + key + ", Slot: " + slot + ", Target: " + address);

        Request request = new Request(command, key, value);

        try {
            return sendRequestToNode(host, port, request);
        } catch (IOException e) {
            throw new IOException("连接失败: " + e.getMessage());
        }
    }

    /**
     * 向指定节点发送请求
     * 
     * 重定向处理机制：
     * 1. 发送请求到目标节点
     * 2. 如果收到MOVED响应，解析重定向信息
     * 3. 更新槽位缓存映射
     * 4. 自动重试到正确的节点
     * 
     * @param host    目标节点主机
     * @param port    目标节点端口
     * @param request 请求对象
     * @return 服务器响应
     * @throws IOException 网络异常
     */
    private Response sendRequestToNode(String host, int port, Request request) throws IOException {
        String address = host + ":" + port;

        // 获取或创建连接
        Socket socket = getOrCreateConnection(address);
        BufferedWriter writer = writerPool.get(address);
        BufferedReader reader = readerPool.get(address);

        if (socket == null || writer == null || reader == null) {
            throw new IOException("无法建立连接到 " + address);
        }

        try {
            // 发送请求
            writer.write(request.toLine() + "\n");
            writer.flush();

            // 读取响应
            String line = reader.readLine();
            if (line == null)
                throw new IOException("无响应");

            // 处理 MOVED 重定向响应
            // 格式：MOVED <slot> <target-host:port> 或 ERROR MOVED <slot> <target-host:port>
            if (line.startsWith("MOVED") || line.contains("MOVED")) {
                String[] parts = line.split(" ");
                int movedSlot = -1;
                String newAddress = null;

                // 查找MOVED关键字和对应的槽位、地址
                for (int i = 0; i < parts.length; i++) {
                    if (parts[i].equals("MOVED") && i + 2 < parts.length) {
                        try {
                            movedSlot = Integer.parseInt(parts[i + 1]);
                            newAddress = parts[i + 2];
                            break;
                        } catch (NumberFormatException e) {
                            // 忽略解析错误，继续查找
                        }
                    }
                }

                if (movedSlot != -1 && newAddress != null) {
                    // 更新槽位缓存映射
                    slotToNodeMap.put(movedSlot, newAddress);

                    System.out.println("[Client] 收到 MOVED 重定向，重试到节点 " + newAddress);
                    System.out.println("[DEBUG] 更新槽位映射: " + movedSlot + " -> " + newAddress);

                    // 解析新地址并重试
                    String[] addr = newAddress.split(":");
                    return sendRequestToNode(addr[0], Integer.parseInt(addr[1]), request);
                }
            }

            // 解析正常响应
            return Response.parse(line);
        } catch (IOException e) {
            // 连接可能已断开，移除连接池中的连接
            removeConnection(address);
            throw e;
        }
    }

    /**
     * 获取或创建到指定地址的连接
     */
    private Socket getOrCreateConnection(String address) throws IOException {
        Socket socket = connectionPool.get(address);

        if (socket == null || socket.isClosed()) {
            // 创建新连接
            String[] parts = address.split(":");
            String host = parts[0];
            int port = Integer.parseInt(parts[1]);

            socket = new Socket(host, port);
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));
            BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));

            // 缓存连接
            connectionPool.put(address, socket);
            writerPool.put(address, writer);
            readerPool.put(address, reader);
        }

        return socket;
    }

    /**
     * 移除指定地址的连接
     */
    private void removeConnection(String address) {
        Socket socket = connectionPool.remove(address);
        BufferedWriter writer = writerPool.remove(address);
        BufferedReader reader = readerPool.remove(address);

        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException e) {
            // 忽略关闭异常
        }
    }

    /**
     * 关闭所有连接
     */
    public void close() {
        for (String address : connectionPool.keySet()) {
            removeConnection(address);
        }
    }
}
