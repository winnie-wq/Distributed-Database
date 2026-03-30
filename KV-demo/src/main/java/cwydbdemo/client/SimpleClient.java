package cwydbdemo.client;

import cwydbdemo.api.Request;
import cwydbdemo.api.Response;

import java.io.*;
import java.net.Socket;
import java.util.Scanner;

public class SimpleClient {

    private Socket socket;
    private BufferedReader reader;
    private BufferedWriter writer;

    public void connect() {
        try {
            socket = new Socket("localhost", 8889);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));
            System.out.println("已连接服务器");
        } catch (IOException e) {
            System.err.println("连接服务器失败: " + e.getMessage());
            System.err.println("请确保服务端已启动 (ServerMain.java)");
            socket = null;
            reader = null;
            writer = null;
        }
    }

    public void send(Request request) {
        if (!isConnected()) {
            System.err.println("未连接到服务器，请先启动服务端");
            return;
        }
        try {
            writer.write(request.toLine() + "\n");
            writer.flush();
        } catch (IOException e) {
            System.err.println("发送请求失败: " + e.getMessage());
        }
    }

    public Response receive() {
        if (!isConnected()) {
            System.err.println("未连接到服务器");
            return null;
        }
        try {
            String line = reader.readLine();
            if (line == null)
                return null;
            return Response.parse(line);
        } catch (IOException e) {
            System.err.println("接收响应失败: " + e.getMessage());
            return null;
        }
    }

    public boolean isConnected() {
        return socket != null && !socket.isClosed() && writer != null;
    }

    public void close() throws IOException {
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
    }

    // 支持自动重定向的发送方法
    public Response sendWithRedirect(Request request, String host, int port) {
        try (
                Socket tempSocket = new Socket(host, port);
                BufferedWriter tempWriter = new BufferedWriter(new OutputStreamWriter(tempSocket.getOutputStream()));
                BufferedReader tempReader = new BufferedReader(new InputStreamReader(tempSocket.getInputStream()))) {
            tempWriter.write(request.toLine() + "\n");
            tempWriter.flush();
            String line = tempReader.readLine();
            if (line != null && (line.startsWith("MOVED") || line.contains("MOVED"))) {
                // 兼容 ERROR MOVED ... 格式
                String[] parts = line.split(" ");
                for (int i = 0; i < parts.length; i++) {
                    if (parts[i].equals("MOVED") && i + 2 < parts.length) {
                        String[] addr = parts[i + 2].split(":");
                        String newHost = addr[0];
                        int newPort = Integer.parseInt(addr[1]);
                        System.out.println("[Client] 自动重定向到 " + newHost + ":" + newPort);
                        return sendWithRedirect(request, newHost, newPort);
                    }
                }
            }
            return Response.parse(line);
        } catch (IOException e) {
            System.err.println("发送请求失败: " + e.getMessage());
            return null;
        }
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        System.out.print("请输入要连接的端口号（如8888）: ");
        int port = Integer.parseInt(scanner.nextLine().trim());
        String host = "localhost";

        System.out.println("请输入命令（PUT key json_value / GET key / DEL key / QUIT）：");

        SimpleClient client = new SimpleClient();
        while (true) {
            System.out.print("> ");
            String input = scanner.nextLine().trim();
            if (input.equalsIgnoreCase("QUIT")) {
                System.out.println("退出客户端");
                break;
            }
            String[] parts = input.split(" ", 3);
            if (parts.length < 2) {
                System.out.println("命令格式错误");
                continue;
            }
            String cmd = parts[0].toUpperCase();
            String key = parts[1];
            String value = parts.length == 3 ? parts[2] : null;

            Request req = new Request(cmd, key, value);
            Response resp = client.sendWithRedirect(req, host, port);
            if (resp != null) {
                System.out.println("响应: " + resp.getMessage());
            } else {
                System.out.println("无响应或连接已断开");
                break;
            }
        }
        scanner.close();
    }
}
