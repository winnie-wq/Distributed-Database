package cwydbdemo.client;
//client 客户端接口
import cwydbdemo.api.Request;
import cwydbdemo.api.Response;

public interface Client {
    void connect();
    void send(Request request);
    Response receive();
}