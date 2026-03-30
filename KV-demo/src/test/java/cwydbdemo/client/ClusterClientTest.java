package cwydbdemo.client;

import cwydbdemo.api.Response;
import java.io.IOException;

public class ClusterClientTest {
  public static void main(String[] args) throws IOException {
    RedisClusterClient client = new RedisClusterClient("127.0.0.1", 8888);

    // PUT
    Response res1 = client.sendCommand("PUT", "user123", "{\"type\":\"string\",\"value\":\"Tom\"}");
    System.out.println("PUT user123: " + res1);

    // GET
    Response res2 = client.sendCommand("GET", "user123", null);
    System.out.println("GET user123: " + res2);

    // DEL
    Response res3 = client.sendCommand("DEL", "user123", null);
    System.out.println("DEL user123: " + res3);
  }
}