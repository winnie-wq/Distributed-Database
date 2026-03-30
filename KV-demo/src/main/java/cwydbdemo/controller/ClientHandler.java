package cwydbdemo.controller;

import cwydbdemo.api.Protocol;
import cwydbdemo.api.Request;
import cwydbdemo.api.Response;
import cwydbdemo.core.ClusterManager;
import cwydbdemo.core.CRC16Util;
import cwydbdemo.model.NodeInfo;
import cwydbdemo.service.MemTableManager;
import cwydbdemo.service.ValueWrapper;

import java.io.*;
import java.net.Socket;
import java.util.List;

/**
 * 客户端连接处理器 - 处理集群模式下的客户端请求
 * 
 * 主要功能：
 * 1. 解析客户端请求
 * 2. 槽位路由判断
 * 3. MOVED重定向处理
 * 4. 读写操作执行
 * 5. 响应返回
 */
public class ClientHandler implements Runnable {
    private final Socket socket;
    private final MemTableManager manager;
    private final ClusterManager clusterManager;

    public ClientHandler(Socket socket, MemTableManager manager, ClusterManager clusterManager) {
        this.socket = socket;
        this.manager = manager;
        this.clusterManager = clusterManager;
    }

    @Override
    public void run() {
        System.out.println("[Client] 已连接：" + socket.getInetAddress());

        try (
                BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                // 处理 PING 命令 - 用于健康检查
                if (line.startsWith("PING")) {
                    writer.write("PONG " + clusterManager.getLocalNode().getAddress() + "\n");
                    writer.flush();
                    continue;
                }

                // 解析客户端请求
                Request request;
                try {
                    request = Request.parse(line);
                } catch (IllegalArgumentException e) {
                    writer.write(Response.error("请求格式错误: " + e.getMessage()).toString() + "\n");
                    writer.flush();
                    continue;
                }

                String cmd = request.getCommand().toUpperCase();
                String key = request.getKey();
                String valueStr = request.getValue();

                // 集群模式下的核心逻辑：根据key计算槽位，判断是否由当前节点处理
                int slot = CRC16Util.getSlot(key);
                if (!clusterManager.ownsSlot(slot)) {
                    // 当前节点不负责该槽位，需要重定向
                    NodeInfo target = clusterManager.findNodeForSlot(slot);
                    if (target != null) {
                        // 返回 MOVED 重定向响应
                        // 格式：MOVED <slot> <target-host:port>
                        String movedMsg = "MOVED " + slot + " " + target.getHost() + ":" + target.getPort();
                        writer.write(Response.error(movedMsg).toString() + "\n");
                        writer.flush();
                    } else {
                        writer.write(Response.error("槽 " + slot + " 无主节点").toString() + "\n");
                        writer.flush();
                    }
                    continue; // 重定向后不执行后续操作
                }

                // 当前节点负责该槽位，执行具体的读写操作
                Response response;
                switch (cmd) {
                    case Protocol.PUT:
                        // 写操作：直接写入到当前节点（主节点）
                        if (valueStr == null) {
                            response = Response.error("PUT 命令缺少值");
                        } else {
                            try {
                                ValueWrapper value = ValueWrapper.fromJson(valueStr);
                                manager.write(key, value);
                                response = Response.ok("OK");
                            } catch (Exception ex) {
                                response = Response.error("写入失败: " + ex.getMessage());
                            }
                        }
                        break;

                    case Protocol.GET:
                        // 读操作：从当前节点读取数据
                        // 注意：当前实现所有读操作都发送到主节点
                        // 可以优化为：读操作可以发送到从节点以提高性能
                        try {
                            ValueWrapper val = manager.read(key);
                            if (val == null || val.isDeleted()) {
                                response = Response.ok("(nil)");
                            } else {
                                response = Response.ok(val.toJson());
                            }
                        } catch (Exception ex) {
                            response = Response.error("读取失败: " + ex.getMessage());
                        }
                        break;

                    case Protocol.DEL:
                        // 删除操作：写入墓碑标记
                        try {
                            manager.write(key, ValueWrapper.tombstone(key));
                            response = Response.ok("OK");
                        } catch (Exception ex) {
                            response = Response.error("删除失败: " + ex.getMessage());
                        }
                        break;

                    case "EXISTS":
                        // 判断key是否存在且未被删除
                        try {
                            ValueWrapper val = manager.read(key);
                            if (val == null || val.isDeleted()) {
                                response = Response.ok("0");
                            } else {
                                response = Response.ok("1");
                            }
                        } catch (Exception ex) {
                            response = Response.error("EXISTS失败: " + ex.getMessage());
                        }
                        break;

                    case "MSET":
                        // 格式: MSET key1 json1 key2 json2 ...
                        String[] msetArgs = line.split(" ");
                        if ((msetArgs.length - 1) % 2 != 0) {
                            response = Response.error("MSET参数数量不匹配");
                        } else {
                            int msetCount = 0;
                            try {
                                for (int i = 1; i < msetArgs.length; i += 2) {
                                    String mKey = msetArgs[i];
                                    String mVal = msetArgs[i + 1];
                                    manager.write(mKey, ValueWrapper.fromJson(mVal));
                                    msetCount++;
                                }
                                response = Response.ok("OK " + msetCount);
                            } catch (Exception ex) {
                                response = Response.error("MSET写入失败: " + ex.getMessage());
                            }
                        }
                        break;
                    case "MGET":
                        // 格式: MGET key1 key2 ...
                        String[] mgetArgs = line.split(" ");
                        List<String> mgetResults = new java.util.ArrayList<>();
                        try {
                            for (int i = 1; i < mgetArgs.length; i++) {
                                ValueWrapper v = manager.read(mgetArgs[i]);
                                mgetResults.add((v == null || v.isDeleted()) ? "(nil)" : v.toJson());
                            }
                            response = Response.ok(mgetResults.toString());
                        } catch (Exception ex) {
                            response = Response.error("MGET读取失败: " + ex.getMessage());
                        }
                        break;
                    case "MDEL":
                        // 格式: MDEL key1 key2 ...
                        String[] mdelArgs = line.split(" ");
                        int mdelCount = 0;
                        try {
                            for (int i = 1; i < mdelArgs.length; i++) {
                                manager.write(mdelArgs[i], ValueWrapper.tombstone(mdelArgs[i]));
                                mdelCount++;
                            }
                            response = Response.ok("OK " + mdelCount);
                        } catch (Exception ex) {
                            response = Response.error("MDEL删除失败: " + ex.getMessage());
                        }
                        break;

                    case "QUIT":
                        writer.write(Response.ok("Bye").toString() + "\n");
                        writer.flush();
                        socket.close();
                        return;

                    default:
                        response = Response.error("未知命令: " + cmd);
                }

                // 返回执行结果
                writer.write(response.toString() + "\n");
                writer.flush();
            }
        } catch (IOException e) {
            System.err.println("[ClientHandler] 连接异常: " + e.getMessage());
        } finally {
            try {
                if (!socket.isClosed())
                    socket.close();
            } catch (IOException ignore) {
            }
        }
    }
}
