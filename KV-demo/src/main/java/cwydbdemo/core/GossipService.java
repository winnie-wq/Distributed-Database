package cwydbdemo.core;

import cwydbdemo.model.NodeInfo;
import cwydbdemo.util.NetworkUtil;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.util.*;
import java.util.concurrent.*;

public class GossipService {
    private final ClusterManager clusterManager;
    private final NodeInfo localNode;
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    private final Map<NodeInfo, Long> lastPingTimes = new ConcurrentHashMap<>();
    private final long pingIntervalMillis = 3000;
    private final long pingTimeoutMillis = 5000;

    public GossipService(ClusterManager clusterManager) {
        this.clusterManager = clusterManager;
        this.localNode = clusterManager.getLocalNode();
    }

    public void start() {
        scheduler.scheduleAtFixedRate(this::pingPeers, 0, pingIntervalMillis, TimeUnit.MILLISECONDS);
    }

    private void pingPeers() {
        List<NodeInfo> peers = clusterManager.getAllOtherNodes();
        for (NodeInfo peer : peers) {
            new Thread(() -> {
                try (Socket socket = new Socket(peer.getHost(), peer.getPort());
                        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));
                        BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

                    writer.write("PING " + localNode.getAddress() + "\n");
                    writer.flush();

                    socket.setSoTimeout((int) pingTimeoutMillis);
                    String line = reader.readLine();

                    if (line != null && line.startsWith("PONG")) {
                        lastPingTimes.put(peer, System.currentTimeMillis());
                        clusterManager.markAlive(peer);
                    } else {
                        checkTimeout(peer);
                    }

                } catch (Exception e) {
                    checkTimeout(peer);
                }
            }).start();
        }
    }

    private void checkTimeout(NodeInfo peer) {
        Long last = lastPingTimes.getOrDefault(peer, 0L);
        long now = System.currentTimeMillis();
        if (now - last > pingTimeoutMillis) {
            clusterManager.markSuspect(peer); // 标记为 PFAIL
        }
    }

    public void stop() {
        scheduler.shutdownNow();
    }
}
