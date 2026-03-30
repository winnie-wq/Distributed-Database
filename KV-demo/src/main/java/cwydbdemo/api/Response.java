package cwydbdemo.api;
//服务器返回给客户端的结果

public class Response {
    private final String status; // OK 或 ERROR
    private final String message;

    public Response(String status, String message) {
        this.status = status;
        this.message = message;
    }

    public String getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }

    public static Response ok() {
        return new Response("OK", "OK");
    }

    public static Response ok(String message) {
        return new Response("OK", message);
    }

    public static Response error(String message) {
        return new Response("ERROR", message);
    }

    @Override
    public String toString() {
        // 对于 (nil) 这种特殊情况，它本身就是消息，不需要状态码
        if ("(nil)".equals(message)) {
            return message;
        }
        // 对于单行 JSON，它本身也是消息
        if (message.startsWith("{") && message.endsWith("}")) {
            return message;
        }
        return status + " " + message;
    }

    public static Response parse(String line) {
        if (line == null) {
            return null;
        }
        // 直接返回的就是消息的场景
        if ("(nil)".equals(line) || (line.startsWith("{") && line.endsWith("}"))) {
            return new Response("OK", line);
        }

        String[] parts = line.split(" ", 2);
        String status = parts[0];
        String msg = parts.length > 1 ? parts[1] : "";

        if ("OK".equalsIgnoreCase(status)) {
            return new Response("OK", msg);
        } else if ("ERROR".equalsIgnoreCase(status)) {
            return new Response("ERROR", msg);
        }
        // 兼容直接返回消息的旧格式
        return new Response("OK", line);
    }

    public boolean isOk() {
        return "OK".equals(status);
    }
}