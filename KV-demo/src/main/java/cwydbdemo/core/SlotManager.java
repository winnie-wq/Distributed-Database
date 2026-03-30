package cwydbdemo.core;
//负责槽位分配与查询

import cwydbdemo.model.NodeInfo;
import java.util.*;

public class SlotManager {
    private static final int TOTAL_SLOTS = 16384;
    private final Map<Integer, NodeInfo> slotToNode = new TreeMap<>();

    public void assignSlots(List<NodeInfo> masters) {
        if (masters.isEmpty()) {
            System.out.println("[SlotManager] 警告：没有主节点，无法分配槽位");
            return;
        }

        int slotsPerNode = TOTAL_SLOTS / masters.size();
        for (int i = 0; i < TOTAL_SLOTS; i++) {
            int nodeIndex = i / slotsPerNode;
            // 防止数组越界，确保 nodeIndex 在有效范围内
            if (nodeIndex >= masters.size()) {
                nodeIndex = masters.size() - 1;
            }
            NodeInfo node = masters.get(nodeIndex);
            slotToNode.put(i, node);
        }

        System.out.println("[SlotManager] 槽位分配完成，共 " + TOTAL_SLOTS + " 个槽位分配给 " + masters.size() + " 个主节点");
    }

    public NodeInfo getNodeForSlot(int slot) {
        return slotToNode.get(slot);
    }

    public NodeInfo getNodeForKey(String key) {
        int slot = CRC16Util.getSlot(key);
        return getNodeForSlot(slot);
    }

    public int getSlot(String key) {
        return CRC16Util.getSlot(key);
    }
}
