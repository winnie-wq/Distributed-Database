package cwydbdemo.client;

import cwydbdemo.api.Request;
import cwydbdemo.api.Response;
import org.junit.jupiter.api.*;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class SimpleClientTest {

    private static SimpleClient client;

    @BeforeAll
    public static void setup() {
        client = new SimpleClient();
        client.connect();
    }

    @AfterAll
    public static void teardown() throws IOException {
        if (client != null && client.isConnected()) {
            client.close();
        }
    }

    @Test
    @Order(1)
    public void testPut() {
        Request req = new Request("PUT", "key1", "\"Hello, World!\"");
        client.send(req);
        Response resp = client.receive();
        assertNotNull(resp);
        assertTrue(resp.isOk());
        System.out.println("PUT响应: " + resp.getMessage());
    }

    @Test
    @Order(2)
    public void testGet() {
        Request req = new Request("GET", "key1", null);
        client.send(req);
        Response resp = client.receive();
        assertNotNull(resp);
        assertTrue(resp.isOk());
        assertEquals("\"Hello, World!\"", resp.getMessage());
        System.out.println("GET响应: " + resp.getMessage());
    }

    @Test
    @Order(3)
    public void testDel() {
        Request req = new Request("DEL", "key1", null);
        client.send(req);
        Response resp = client.receive();
        assertNotNull(resp);
        assertTrue(resp.isOk());
        System.out.println("DEL响应: " + resp.getMessage());

        // 再次GET验证删除
        req = new Request("GET", "key1", null);
        client.send(req);
        resp = client.receive();
        assertNotNull(resp);
        assertTrue(resp.isOk());
        assertEquals("NULL", resp.getMessage());
        System.out.println("DEL后GET响应: " + resp.getMessage());
    }
}
