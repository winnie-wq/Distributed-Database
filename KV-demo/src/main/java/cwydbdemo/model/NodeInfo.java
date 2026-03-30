package cwydbdemo.model;
//表示一个节点的基本信息

public class NodeInfo {
    private final String host;
    private final int port;
    private boolean isMaster;
    private boolean isAlive = true;

    public NodeInfo(String host, int port, boolean isMaster) {
        this.host = host;
        this.port = port;
        this.isMaster = isMaster;
    }

    public String getHost() { return host; }
    public int getPort() { return port; }
    public boolean isMaster() { return isMaster; }
    public boolean isAlive() { return isAlive; }

    public void setMaster(boolean master) { this.isMaster = master; }
    public void setAlive(boolean alive) { this.isAlive = alive; }

    public String getAddress() {
        return host + ":" + port;
    }

    @Override
    public String toString() {
        return (isMaster ? "Master" : "Slave") + "@" + getAddress();
    }
}
