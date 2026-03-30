package cwydbdemo.api;

public class RequestResponseTest {
  public static void main(String[] args) {
    Request req = new Request(Protocol.PUT, "user1", "{\"name\":\"Tom\"}");
    String line = req.toLine(); // "PUT user1 {\"name\":\"Tom\"}"

    Request parsed = Request.parse(line);
    System.out.println(parsed.getCommand()); // PUT
    System.out.println(parsed.getKey()); // user1
    System.out.println(parsed.getValue()); // {"name":"Tom"}

    Response resp = Response.ok("Success");
    System.out.println(resp); // OK Success
  }
}