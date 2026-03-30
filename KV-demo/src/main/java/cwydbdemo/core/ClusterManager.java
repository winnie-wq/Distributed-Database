package cwydbdemo.core;
//负责节点注册、PING/PONG 健康检查、角色判断等集群管理

import cwydbdemo.model.NodeInfo;
import java.util.*;
import java.util.concurrent.*;
import java.net.Socket;
import java.io.*;

/**
 * 集群管理器 - 负责整个分布式集群的管理
 * 
 * 主要功能：
 * 1. 节点注册和管理
 * 2. 槽位分配和查询
 * 3. 健康检查和故障检测
 * 4. 主从数据同步
 * 5. 故障转移处理
 */
public class ClusterManager {
  // 所有节点列表（包括本地节点）
  private final List<NodeInfo> allNodes = new CopyOnWriteArrayList<>();
  // 槽位管理器，负责16384个哈希槽的分配
  private final SlotManager slotManager = new SlotManager();
  // 本地节点信息
  private final NodeInfo localNode;

  public ClusterManager(NodeInfo localNode) {
    this.localNode = localNode;
    this.localNode.setMaster(true); // 默认当前为主节点
    allNodes.add(localNode);
  }

  /**
   * 注册新节点到集群
   * 
   * @param node 要注册的节点信息
   */
  public void registerNode(NodeInfo node) {
    allNodes.add(node);
  }

  /**
   * 初始化槽位分配
   * 将16384个哈希槽均匀分配给所有主节点
   * 确保所有节点使用相同的分配策略
   */
  public void initSlots() {
    // 获取所有主节点并按地址排序，确保一致性
    List<NodeInfo> masters = getMasterNodes();
    masters.sort(Comparator.comparing(NodeInfo::getAddress));

    // 打印槽位分配信息，便于调试
    System.out.println("[ClusterManager] 初始化槽位分配，主节点数量: " + masters.size());
    for (int i = 0; i < masters.size(); i++) {
      System.out.println("[ClusterManager] 主节点 " + i + ": " + masters.get(i).getAddress());
    }

    slotManager.assignSlots(masters);

    // 打印当前节点负责的槽位范围
    if (localNode.isMaster()) {
      int startSlot = -1, endSlot = -1;
      for (int i = 0; i < 16384; i++) {
        if (slotManager.getNodeForSlot(i).equals(localNode)) {
          if (startSlot == -1)
            startSlot = i;
          endSlot = i;
        }
      }
      System.out.println("[ClusterManager] 当前节点负责槽位范围: " + startSlot + "-" + endSlot);
    }
  }

  public SlotManager getSlotManager() {
    return slotManager;
  }

  /**
   * 获取所有主节点列表
   * 
   * @return 主节点列表
   */
  public List<NodeInfo> getMasterNodes() {
    List<NodeInfo> masters = new ArrayList<>();
    for (NodeInfo node : allNodes) {
      if (node.isMaster())
        masters.add(node);
    }
    return masters;
  }

  public NodeInfo getLocalNode() {
    return localNode;
  }

  /**
   * 启动Gossip协议健康检查
   * 定期向其他节点发送PING，检测节点存活状态
   */
  public void gossipHealthCheck() {
    Executors.newSingleThreadScheduledExecutor().scheduleAtFixedRate(() -> {
      for (NodeInfo node : allNodes) {
        if (node == localNode)
          continue;
        boolean alive = ping(node);
        node.setAlive(alive);
      }
    }, 1, 5, TimeUnit.SECONDS); // 每5秒检查一次
  }

  /**
   * 向指定节点发送PING请求
   * 
   * @param node 目标节点
   * @return 节点是否存活
   */
  private boolean ping(NodeInfo node) {
    // TODO: 可扩展实现真实 ping，当前模拟所有节点存活
    return true;
  }

  /**
   * 启动从节点数据同步功能
   * 主从读写机制说明：
   * 1. 主节点：负责处理所有读写请求，是数据的权威来源
   * 2. 从节点：作为数据备份，定期从主节点同步数据
   * 3. 读写策略：
   * - 所有写操作都直接发送到主节点
   * - 读操作也直接发送到主节点（当前实现）
   * - 从节点仅作为故障转移时的备用节点
   * 4. 数据同步：从节点定期从主节点拉取最新数据
   */
  public void startSlaveSync(cwydbdemo.service.MemTableManager memTableManager) {
    Executors.newSingleThreadScheduledExecutor().scheduleAtFixedRate(() -> {
      if (!localNode.isMaster()) {
        NodeInfo master = null;
        for (NodeInfo node : allNodes) {
          if (node.isMaster() && node != localNode && node.isAlive()) {
            master = node;
            break;
          }
        }
        if (master == null)
          return;
        try (Socket socket = new Socket(master.getHost(), master.getPort());
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));
            BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
          writer.write("SYNC\n");
          writer.flush();
          String line;
          while ((line = reader.readLine()) != null) {
            String[] parts = line.split("\t", 2);
            if (parts.length == 2) {
              memTableManager.write(parts[0], cwydbdemo.service.ValueWrapper.fromJson(parts[1]));
            }
          }
          System.out.println("[SlaveSync] 从主节点 " + master.getAddress() + " 同步数据");
        } catch (Exception e) {
          System.err.println("[SlaveSync] 同步失败: " + e.getMessage());
        }
      }
    }, 5, 10, TimeUnit.SECONDS); // 每10秒同步一次
  }

  /**
   * 判断当前节点是否拥有指定槽位
   * 
   * 槽位分配机制：
   * 1. 每个key通过CRC16算法计算哈希值
   * 2. 哈希值对16384取模得到槽位号
   * 3. 槽位号决定数据存储在哪个主节点
   * 4. 只有拥有该槽位的节点才能处理对应的读写请求
   * 
   * @param slot 槽位号
   * @return 是否拥有该槽位
   */
  public boolean ownsSlot(int slot) {
    NodeInfo responsibleNode = slotManager.getNodeForSlot(slot);
    return responsibleNode != null && responsibleNode.equals(localNode);
  }

  /**
   * 查找负责指定槽位的节点
   * 
   * @param slot 槽位号
   * @return 负责该槽位的节点
   */
  public NodeInfo findNodeForSlot(int slot) {
    return slotManager.getNodeForSlot(slot);
  }

  /**
   * 标记节点为存活状态
   * 
   * @param node 节点信息
   */
  public void markAlive(NodeInfo node) {
    if (node != null) {
      node.setAlive(true);
      System.out.println("[ClusterManager] 节点 " + node.getAddress() + " 标记为存活");
    }
  }

  /**
   * 标记节点为疑似下线 (PFAIL)
   * 当节点响应超时时，标记为疑似下线
   * 
   * @param node 节点信息
   */
  public void markSuspect(NodeInfo node) {
    if (node != null) {
      node.setAlive(false);
      System.out.println("[ClusterManager] 节点 " + node.getAddress() + " 标记为疑似下线 (PFAIL)");
    }
  }

  /**
   * 标记节点为确认下线 (FAIL) - 多数节点确认后
   * 当多数主节点都认为某个节点下线时，标记为确认下线
   * 
   * @param node 节点信息
   */
  public void markFailed(NodeInfo node) {
    if (node != null) {
      node.setAlive(false);
      System.out.println("[ClusterManager] 节点 " + node.getAddress() + " 标记为确认下线 (FAIL)");
      // 触发故障转移逻辑
      triggerFailover(node);
    }
  }

  /**
   * 获取除本地节点外的所有其他节点
   * 
   * @return 其他节点列表
   */
  public List<NodeInfo> getAllOtherNodes() {
    List<NodeInfo> otherNodes = new ArrayList<>();
    for (NodeInfo node : allNodes) {
      if (!node.equals(localNode)) {
        otherNodes.add(node);
      }
    }
    return otherNodes;
  }

  /**
   * 故障转移触发逻辑
   * 检测到主节点FAIL时，从节点自动提升为主节点并重新分配槽位
   */
  public void triggerFailover(NodeInfo failedNode) {
    if (failedNode.isMaster()) {
      // 1. 查找该主节点的从节点
      NodeInfo slave = null;
      for (NodeInfo node : allNodes) {
        if (!node.isMaster() && node.isAlive()) {
          slave = node;
          break;
        }
      }
      if (slave != null) {
        slave.setMaster(true);
        System.out.println("[Failover] 从节点 " + slave.getAddress() + " 成为新主节点");
        // 2. 新主节点重新分配槽位
        initSlots();
        // 3. 通知其他节点（可通过Gossip或专门的消息）
      }
    }
  }
}
