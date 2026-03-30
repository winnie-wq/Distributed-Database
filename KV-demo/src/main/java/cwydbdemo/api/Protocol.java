package cwydbdemo.api;
//定义支持的命令类型

public class Protocol {
    public static final String PUT = "PUT";
    public static final String GET = "GET";
    public static final String DEL = "DEL";

    // 可选扩展命令
    public static final String OK = "OK";
    public static final String ERROR = "ERROR";
}