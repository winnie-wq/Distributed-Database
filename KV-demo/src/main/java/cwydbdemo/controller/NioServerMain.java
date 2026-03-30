package cwydbdemo.controller;

import cwydbdemo.core.ClusterManager;
import cwydbdemo.model.NodeInfo;
import cwydbdemo.service.MemTableManager;
import cwydbdemo.service.SSTableManager;
import cwydbdemo.service.WalManager;
import cwydbdemo.util.ConfigLoader;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class NioServerMain {
  private static final int BUFFER_SIZE = 4096;
  private static final int THREAD_POOL_SIZE = 16;

  public static void main(String[] args) throws Exception {
    // 1. 加载配置
    String host = ConfigLoader.get("node.host");
    int port = ConfigLoader.getInt("node.port");
    boolean isMaster = ConfigLoader.get("node.role").equalsIgnoreCase("master");
    NodeInfo localNode = new NodeInfo(host, port, isMaster);
    ClusterManager clusterManager = new ClusterManager(localNode);
    clusterManager.initSlots();
    clusterManager.gossipHealthCheck();
    WalManager walManager = new WalManager();
    SSTableManager sstableManager = new SSTableManager("data/sstable");
    MemTableManager memTableManager = new MemTableManager(walManager, sstableManager);

    // 2. 初始化NIO
    ServerSocketChannel serverChannel = ServerSocketChannel.open();
    serverChannel.configureBlocking(false);
    serverChannel.socket().bind(new InetSocketAddress(port));
    Selector selector = Selector.open();
    serverChannel.register(selector, SelectionKey.OP_ACCEPT);
    System.out.println("[NioServer] 启动成功，监听端口 " + port);

    // 3. 线程池处理业务
    ExecutorService workerPool = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
    Map<SocketChannel, ByteBuffer> readBuffers = new HashMap<>();
    Map<SocketChannel, Queue<ByteBuffer>> writeBuffers = new HashMap<>();

    // 主事件循环
    while (true) {
      selector.select();// 阻塞等待事件
      Iterator<SelectionKey> it = selector.selectedKeys().iterator();
      while (it.hasNext()) {
        SelectionKey key = it.next();
        it.remove();
        if (key.isAcceptable()) {
          // 处理新连接
          SocketChannel client = serverChannel.accept();
          client.configureBlocking(false);
          client.register(selector, SelectionKey.OP_READ);
          readBuffers.put(client, ByteBuffer.allocate(BUFFER_SIZE));
          writeBuffers.put(client, new LinkedList<>());
          System.out.println("[NioServer] 新连接: " + client.getRemoteAddress());
        } else if (key.isReadable()) {
          // 处理读事件
          SocketChannel client = (SocketChannel) key.channel();
          ByteBuffer buf = readBuffers.get(client);
          int bytesRead = client.read(buf);
          if (bytesRead == -1) {
            closeClient(client, readBuffers, writeBuffers);
            continue;
          }
          buf.flip();
          // 解析完整的命令行
          while (buf.hasRemaining()) {
            int pos = buf.position();
            byte b = buf.get();
            if (b == '\n') {
              // 找到完整命令，提交给线程池处理
              int limit = buf.position();
              int len = limit - pos;
              byte[] lineBytes = new byte[len - 1];
              buf.position(pos);
              buf.get(lineBytes);
              buf.get(); // skip '\n'
              String line = new String(lineBytes).trim();
              // 业务处理交给线程池
              workerPool.submit(() -> {
                String resp = NioServerMain.handleRequest(line, memTableManager, clusterManager);
                synchronized (writeBuffers.get(client)) {
                  writeBuffers.get(client).add(ByteBuffer.wrap((resp + "\n").getBytes()));
                }
                key.interestOps(SelectionKey.OP_READ | SelectionKey.OP_WRITE);
                selector.wakeup();
              });
            }
          }
          buf.compact();
        } else if (key.isWritable()) {
          // 处理写事件
          SocketChannel client = (SocketChannel) key.channel();
          Queue<ByteBuffer> queue = writeBuffers.get(client);
          synchronized (queue) {
            while (!queue.isEmpty()) {
              ByteBuffer out = queue.peek();
              client.write(out);
              if (out.hasRemaining())
                break;
              queue.poll();
            }
            if (queue.isEmpty()) {
              key.interestOps(SelectionKey.OP_READ);
            }
          }
        }
      }
    }
  }

  private static void closeClient(SocketChannel client, Map<SocketChannel, ByteBuffer> readBuffers,
      Map<SocketChannel, Queue<ByteBuffer>> writeBuffers) throws IOException {
    System.out.println("[NioServer] 关闭连接: " + client.getRemoteAddress());
    readBuffers.remove(client);
    writeBuffers.remove(client);
    client.close();
  }

  // 业务处理逻辑（可复用ClientHandler的核心代码）
  private static String handleRequest(String line, MemTableManager memTableManager, ClusterManager clusterManager) {
    try {
      if (line.startsWith("PING")) {
        return "PONG";
      }
      String[] parts = line.split(" ", 4);
      String cmd = parts[0].toUpperCase();
      String key = parts.length > 1 ? parts[1] : null;
      String valueStr = parts.length > 2 ? parts[2] : null;
      // 集群槽位路由判断
      if (key != null && !cmd.equals("CLUSTER") && !cmd.equals("KEYS") && !cmd.equals("QUIT")) {
        int slot = cwydbdemo.core.CRC16Util.getSlot(key);
        if (!clusterManager.ownsSlot(slot)) {
          cwydbdemo.model.NodeInfo target = clusterManager.findNodeForSlot(slot);
          if (target != null) {
            return "ERROR MOVED " + slot + " " + target.getHost() + ":" + target.getPort();
          } else {
            return "ERROR 槽 " + slot + " 无主节点";
          }
        }
      }
      switch (cmd) {
        case "PUT":
          if (key == null || valueStr == null)
            return "ERROR PUT命令缺少参数";
          memTableManager.write(key, cwydbdemo.service.ValueWrapper.fromJson(valueStr));
          return "OK";
        case "GET":
          if (key == null)
            return "ERROR GET命令缺少参数";
          cwydbdemo.service.ValueWrapper val = memTableManager.read(key);
          return val == null || val.isDeleted() ? "(nil)" : val.toJson();
        case "DEL":
          if (key == null)
            return "ERROR DEL命令缺少参数";
          memTableManager.write(key, cwydbdemo.service.ValueWrapper.tombstone(key));
          return "OK";
        case "EXISTS":
          if (key == null)
            return "ERROR EXISTS命令缺少参数";
          val = memTableManager.read(key);
          return (val != null && !val.isDeleted()) ? "1" : "0";
        case "TYPE":
          if (key == null)
            return "ERROR TYPE命令缺少参数";
          val = memTableManager.read(key);
          return (val == null || val.isDeleted()) ? "none" : val.getType();
        case "KEYS":
          Iterable<String> keys = memTableManager.getActiveMemTable().keys();
          StringBuilder sb = new StringBuilder();
          for (String k : keys)
            sb.append(k).append(" ");
          return sb.toString().trim();
        case "RANGE":
          if (parts.length < 3)
            return "ERROR RANGE命令缺少参数";
          Map<String, cwydbdemo.service.ValueWrapper> range = memTableManager.getActiveMemTable().rangeQuery(parts[1],
              parts[2]);
          return range.keySet().toString();
        case "CLUSTER":
          if (parts.length < 2)
            return "ERROR CLUSTER命令缺少子命令";
          String sub = parts[1].toUpperCase();
          if (sub.equals("SLOTS")) {
            return clusterManager.getSlotManager().toString();
          } else if (sub.equals("NODES")) {
            StringBuilder nodes = new StringBuilder();
            for (cwydbdemo.model.NodeInfo n : clusterManager.getMasterNodes()) {
              nodes.append(n.getAddress()).append(" ");
            }
            return nodes.toString().trim();
          } else {
            return "ERROR 未知CLUSTER子命令: " + sub;
          }
        case "QUIT":
          return "Bye";
        case "SYNC":
          // 只允许从节点请求，主节点返回所有MemTable数据
          StringBuilder syncData = new StringBuilder();
          for (Map.Entry<String, cwydbdemo.service.ValueWrapper> entry : memTableManager.getActiveMemTable().getAll()
              .entrySet()) {
            syncData.append(entry.getKey()).append("\t").append(entry.getValue().toJson()).append("\n");
          }
          return syncData.toString();
        case "MSET":
          // 格式: MSET key1 json1 key2 json2 ...
          if (parts.length < 3)
            return "ERROR MSET命令缺少参数";
          String[] msetArgs = line.split(" ");
          if ((msetArgs.length - 1) % 2 != 0)
            return "ERROR MSET参数数量不匹配";
          int msetCount = 0;
          for (int i = 1; i < msetArgs.length; i += 2) {
            String mKey = msetArgs[i];
            String mVal = msetArgs[i + 1];
            memTableManager.write(mKey, cwydbdemo.service.ValueWrapper.fromJson(mVal));
            msetCount++;
          }
          return "OK " + msetCount;
        case "MGET":
          // 格式: MGET key1 key2 ...
          if (parts.length < 2)
            return "ERROR MGET命令缺少参数";
          String[] mgetArgs = line.split(" ");
          List<String> mgetResults = new ArrayList<>();
          for (int i = 1; i < mgetArgs.length; i++) {
            cwydbdemo.service.ValueWrapper v = memTableManager.read(mgetArgs[i]);
            mgetResults.add((v == null || v.isDeleted()) ? "(nil)" : v.toJson());
          }
          return mgetResults.toString();
        case "MDEL":
          // 格式: MDEL key1 key2 ...
          if (parts.length < 2)
            return "ERROR MDEL命令缺少参数";
          String[] mdelArgs = line.split(" ");
          int mdelCount = 0;
          for (int i = 1; i < mdelArgs.length; i++) {
            memTableManager.write(mdelArgs[i], cwydbdemo.service.ValueWrapper.tombstone(mdelArgs[i]));
            mdelCount++;
          }
          return "OK " + mdelCount;
        default:
          return "ERROR 未知命令: " + cmd;
      }
    } catch (Exception e) {
      return "ERROR: " + e.getMessage();
    }
  }
}