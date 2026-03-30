package cwydbdemo.api;
//api 存放通信协议
//客户端发给服务器的请求
public class Request {
    private String command; // PUT / GET / DEL
    private String key;
    private String value; // 可为空，DEL/GET 不需要

    public Request(String command, String key, String value) {
        this.command = command;
        this.key = key;
        this.value = value;
    }

    public String getCommand() {
        return command;
    }

    public String getKey() {
        return key;
    }

    public String getValue() {
        return value;
    }

    // 将请求格式化为文本：PUT key value
    public String toLine() {
        if (value == null || value.isEmpty()) {
            return command + " " + key;
        } else {
            return command + " " + key + " " + value;
        }
    }

    // 将文本解析成 Request 对象
    public static Request parse(String line) {
        String[] parts = line.trim().split(" ", 3); // 最多切三段
        if (parts.length < 2) {
            throw new IllegalArgumentException("请求格式非法: " + line);
        }
        String cmd = parts[0];
        String key = parts[1];
        String value = parts.length == 3 ? parts[2] : null;
        return new Request(cmd, key, value);
    }
}