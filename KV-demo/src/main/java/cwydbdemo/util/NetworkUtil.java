package cwydbdemo.util;
//辅助发送命令

import java.io.*;
import java.net.Socket;

public class NetworkUtil {
    public static String sendCommand(String host, int port, String command) throws IOException {
        try (Socket socket = new Socket(host, port);
             BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream()));
             BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            writer.write(command + "\n");
            writer.flush();
            return reader.readLine();
        }
    }
}
