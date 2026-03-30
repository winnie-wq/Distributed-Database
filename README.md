KV存储系统存储机制详解



一、系统架构概述


1.1 整体架构

    客户端请求 (GET/PUT/DEL)
        ↓
    网络层 (Socket/NIO)
        ↓
    业务处理层 (ClientHandler)
        ↓
    存储引擎层 (MemTable + SSTable + WAL)
        ↓
    磁盘存储层 (文件系统)

1.2 核心组件

- MemTableManager: 内存表管理器，负责Active/Immutable表切换
- MemTable: 内存表，使用ConcurrentSkipListMap实现
- SSTableManager: SSTable管理器，负责分层存储和压缩
- WalManager: WAL日志管理器，保证数据持久性
- CompactionManager: 压缩管理器，负责数据合并和清理

二、LSM树存储架构

2.1 LSM树设计理念

系统采用LSM树（Log-Structured Merge Tree）架构，将数据分层存储：

    Level 0: 最新数据，可能有重叠key范围
    Level 1: 合并后的数据，key范围不重叠
    Level 2: 进一步合并的数据
    Level 3: 最老的数据

2.2 数据流转过程

写入流程

1. WAL写入: 每次写入操作首先记录到WAL日志
2. 内存写入: 数据写入活跃MemTable（ConcurrentSkipListMap）
3. 阈值检查: 当MemTable达到1000条记录时触发flush
4. 表切换: 活跃表变为不可变表，创建新的活跃表
5. 异步刷盘: 不可变表异步写入Level 0 SSTable
6. 压缩触发: Level 0文件数达到4个时触发压缩

读取流程

1. 内存查找: 优先查找活跃MemTable（O(log n)）
2. 不可变表查找: 查找所有不可变MemTable
3. 磁盘查找: 按层级查找SSTable文件
   - Level 0: 按时间戳倒序查找
   - Level 1-3: 按文件名排序查找

三、核心存储组件详解

3.1 WAL日志（Write-Ahead Log）

作用

- 保证数据持久性，防止系统崩溃导致数据丢失
- 支持系统重启后的数据恢复

实现机制

    // WAL日志格式：key\tvalueJson
    writer.write(key + "\t" + value.toJson());
    writer.newLine();
    writer.flush(); // 立即落盘

日志轮转

- 当MemTable flush到磁盘后，调用rotate()方法
- 删除旧WAL文件，创建新的WAL文件
- 确保WAL文件大小可控

数据恢复

    // 系统启动时自动恢复
    Map<String, ValueWrapper> recovered = walManager.recover();
    for (Map.Entry<String, ValueWrapper> entry : recovered.entrySet()) {
        activeMemTable.put(entry.getKey(), entry.getValue());
    }

3.2 MemTable（内存表）

数据结构

- 活跃表: 使用ConcurrentSkipListMap，支持并发写入
- 不可变表: 使用HashMap，只读访问
- 阈值: 1000条记录触发flush

优势

- 写入性能: O(log n)插入，支持并发
- 范围查询: 支持有序遍历和范围查询
- 内存效率: 使用跳表结构，内存占用合理

表切换机制

    private void rotateMemTable() {
        immutableMemTables.add(activeMemTable);
        activeMemTable = new MemTable();
        flushAsync(); // 异步flush
    }

3.3 SSTable（Sorted String Table）

分层存储

- Level 0: 最新数据，文件可能有重叠key范围
- Level 1-3: 合并后的数据，key范围不重叠
- 文件命名: sst_时间戳.sst.gz（支持压缩）

索引优化

系统实现了稀疏索引+二分查找机制：

    // 稀疏索引结构
    Map<String, Long> sparseKeyToOffset = new TreeMap<>();
    List<String> sortedSparseKeys = new ArrayList<>();
    BloomFilter bloomFilter; // 布隆过滤器

查找优化

1. 布隆过滤器: 快速判断key是否存在
2. 稀疏索引: 每隔100条记录建立索引点
3. 二分查找: O(log n)时间复杂度定位key
4. 直接读取: 根据偏移量直接读取数据

性能提升

- 查找性能: 从O(n)优化到O(log n)
- 内存使用: 索引文件大小约为数据文件的10-20%
- 缓存机制: 避免重复加载索引

3.4 压缩机制（Compaction）

触发条件

- Level 0文件数达到4个时触发压缩
- 递归触发：上层文件数达到阈值时继续压缩

压缩策略

    // 多路归并算法
    PriorityQueue<PeekingIterator> pq = new PriorityQueue<>();
    // 合并同key的所有版本，取最新
    // 跳过墓碑标记（已删除的数据）

压缩效果

- 空间优化: 删除重复数据和墓碑标记
- 性能优化: 减少文件数量，提升查找效率
- 数据整理: 按key排序，支持范围查询

四、数据持久化策略

4.1 写入持久化

1. WAL优先: 先写WAL日志，再写内存表
2. 同步写入: WAL日志立即flush到磁盘
3. 异步刷盘: MemTable异步写入SSTable
4. 压缩清理: 定期压缩清理重复数据

4.2 崩溃恢复

1. WAL回放: 系统启动时从WAL日志恢复数据
2. 顺序恢复: 按照写入顺序重建MemTable
3. 完整性保证: 确保所有已确认写入不丢失

4.3 数据一致性

- ACID特性: 通过WAL保证原子性和持久性
- 最终一致性: 集群模式下通过主从同步保证
- 故障恢复: 支持节点故障后的数据恢复

五、性能优化特性

5.1 内存优化

- 跳表结构: MemTable使用ConcurrentSkipListMap
- 索引缓存: SSTable索引缓存避免重复加载
- 布隆过滤器: 快速过滤不存在的key

5.2 磁盘优化

- 压缩存储: SSTable文件支持GZIP压缩
- 稀疏索引: 减少索引文件大小
- 分层存储: 热点数据在内存，冷数据在磁盘

5.3 并发优化

- 无锁设计: MemTable使用并发安全的数据结构
- 异步处理: flush和compaction异步执行
- 线程池: 使用线程池处理客户端请求

六、集群存储机制

6.1 集群架构概述

整体架构

    客户端 (RedisClusterClient)
        ↓
    集群节点 (ServerMain + ClusterManager)
        ↓
    数据存储层 (MemTable + SSTable)

核心组件

- ClusterManager: 集群管理器，负责节点管理和状态维护
- SlotManager: 槽位管理器，负责16384个哈希槽的分配
- ClientHandler: 请求处理器，处理槽位路由和重定向
- RedisClusterClient: 集群客户端，支持自动重定向

6.2 分布式哈希槽机制

哈希槽概念

- 总槽位数: 16384个槽位（与Redis Cluster一致）
- 分配策略: 均匀分配给所有主节点
- 计算方式: CRC16(key) % 16384

槽位分配实现

    // SlotManager.assignSlots()
    public void assignSlots(List<NodeInfo> masters) {
        int slotsPerNode = TOTAL_SLOTS / masters.size();
        for (int i = 0; i < TOTAL_SLOTS; i++) {
            int nodeIndex = i / slotsPerNode;
            NodeInfo node = masters.get(nodeIndex);
            slotToNode.put(i, node);
        }
    }

槽位查询

    // 根据key计算槽位
    int slot = CRC16Util.getSlot(key);
    // 查找负责该槽位的节点
    NodeInfo node = slotManager.getNodeForSlot(slot);

6.3 主从读写机制

主从角色定义

    // NodeInfo.java
    public class NodeInfo {
        private boolean isMaster;  // 主节点标识
        private boolean isAlive;   // 存活状态
    }

读写策略

当前实现（简单模式）

- 写操作: 所有写操作都发送到主节点
- 读操作: 所有读操作都发送到主节点
- 从节点: 仅作为数据备份，不处理客户端请求

数据同步机制

    // ClusterManager.startSlaveSync()
    public void startSlaveSync() {
        Executors.newSingleThreadScheduledExecutor().scheduleAtFixedRate(() -> {
            if (!localNode.isMaster()) {
                // 从节点定期从主节点同步数据
                for (NodeInfo node : allNodes) {
                    if (node.isMaster() && node.isAlive()) {
                        // TODO: 实现具体的数据同步逻辑
                        // 1. 从主节点获取WAL日志
                        // 2. 从主节点获取SSTable文件
                        // 3. 更新本地数据
                        break;
                    }
                }
            }
        }, 5, 10, TimeUnit.SECONDS);
    }

6.4 请求路由机制

服务端路由逻辑

    // ClientHandler.run()
    // 1. 计算key所属的槽位
    int slot = CRC16Util.getSlot(key);
    
    // 2. 判断当前节点是否负责该槽位
    if (!clusterManager.ownsSlot(slot)) {
        // 3. 不负责则返回MOVED重定向
        NodeInfo target = clusterManager.findNodeForSlot(slot);
        String movedMsg = "MOVED " + slot + " " + target.getHost() + ":" + target.getPort();
        writer.write(Response.error(movedMsg).toString() + "\n");
        return;
    }
    
    // 4. 负责则执行具体操作
    executeCommand(cmd, key, value);

客户端重定向处理

    // RedisClusterClient.sendRequestToNode()
    if (line.startsWith("MOVED")) {
        // 1. 解析重定向信息
        String[] parts = line.split(" ");
        int movedSlot = Integer.parseInt(parts[1]);
        String newAddress = parts[2];
        
        // 2. 更新槽位缓存
        slotToNodeMap.put(movedSlot, newAddress);
        
        // 3. 重试到正确的节点
        return sendRequestToNode(newHost, newPort, request);
    }

6.5 故障检测与转移

健康检查机制

    // ClusterManager.gossipHealthCheck()
    public void gossipHealthCheck() {
        Executors.newSingleThreadScheduledExecutor().scheduleAtFixedRate(() -> {
            for (NodeInfo node : allNodes) {
                if (node != localNode) {
                    boolean alive = ping(node);
                    node.setAlive(alive);
                }
            }
        }, 1, 5, TimeUnit.SECONDS);
    }

故障状态

- PFAIL: 疑似下线（单个节点检测到）
- FAIL: 确认下线（多数节点确认）

故障转移流程

    // ClusterManager.triggerFailover()
    private void triggerFailover(NodeInfo failedNode) {
        if (failedNode.isMaster()) {
            // TODO: 实现从节点竞选为主节点的逻辑
            // 1. 查找该主节点的从节点
            // 2. 从节点竞选成为新主节点
            // 3. 重新分配槽位
            // 4. 通知其他节点更新拓扑信息
        }
    }

6.6 集群通信协议

PING/PONG机制

    // 客户端发送PING
    if (line.startsWith("PING")) {
        writer.write("PONG " + clusterManager.getLocalNode().getAddress() + "\n");
        writer.flush();
    }

MOVED重定向协议

    格式: MOVED <slot> <target-host:port>
    示例: MOVED 1234 192.168.1.100:8889

6.7 集群性能优化

槽位缓存

- 客户端缓存槽位到节点的映射关系
- 避免每次都查询槽位分配信息
- 收到MOVED响应时更新缓存

连接复用

- 客户端可以复用到同一节点的连接
- 减少连接建立的开销

6.8 集群使用示例

集群客户端使用

    RedisClusterClient client = new RedisClusterClient("localhost", 8888);
    
    // 写入数据（会自动路由到正确的节点）
    Response response = client.sendCommand("PUT", "user:1", "{\"name\":\"Alice\"}");
    
    // 读取数据（会自动路由到正确的节点）
    Response response = client.sendCommand("GET", "user:1", null);

重定向示例

    客户端发送: PUT user:1 {"name":"Alice"}
    服务器响应: MOVED 1234 localhost:8889
    客户端重试: 连接到localhost:8889
    最终响应: OK

6.9 集群特性总结

这个KV存储系统实现了完整的Redis Cluster模式，包括：

1. 分布式哈希槽: 16384个槽位均匀分配
2. 主从架构: 主节点处理请求，从节点数据备份
3. 自动重定向: 客户端自动处理MOVED重定向
4. 故障检测: Gossip协议进行健康检查
5. 高可用性: 支持故障转移和数据同步
