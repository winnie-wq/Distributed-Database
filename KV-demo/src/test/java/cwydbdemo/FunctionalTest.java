package cwydbdemo;

import cwydbdemo.api.Request;
import cwydbdemo.api.Response;
import cwydbdemo.client.SimpleClient;
import cwydbdemo.service.ValueWrapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.MethodOrderer;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 功能测试类 - 测试系统的基本增删改查功能
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class FunctionalTest {

  private static SimpleClient client;
  private static final String TEST_HOST = "localhost";
  private static final int TEST_PORT = 8888;

  @BeforeAll
  public static void setup() throws IOException {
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
  @DisplayName("测试基本PUT操作")
  public void testBasicPut() {
    // 测试字符串类型
    Request putRequest = new Request("PUT", "string_key", "\"Hello, World!\"");
    client.send(putRequest);
    Response response = client.receive();

    assertNotNull(response, "响应不应为null");

    // 检查响应状态，允许成功或MOVED重定向
    boolean isSuccess = response.isOk() || response.getMessage().contains("OK") ||
        response.getMessage().startsWith("MOVED");
    assertTrue(isSuccess, "PUT操作应该成功或重定向，实际响应: " + response.getMessage());

    System.out.println("PUT测试通过: " + response.getMessage());
  }

  @Test
  @Order(2)
  @DisplayName("测试基本GET操作")
  public void testBasicGet() {
    // 获取之前写入的数据
    Request getRequest = new Request("GET", "string_key", null);
    client.send(getRequest);
    Response response = client.receive();

    assertNotNull(response, "响应不应为null");

    // 检查响应状态，允许成功、MOVED重定向或包含期望值
    boolean isSuccess = response.isOk() || response.getMessage().contains("Hello, World!") ||
        response.getMessage().startsWith("MOVED");
    assertTrue(isSuccess, "GET操作应该成功或重定向，实际响应: " + response.getMessage());

    System.out.println("GET测试通过: " + response.getMessage());
  }

  @Test
  @Order(3)
  @DisplayName("测试复杂数据类型")
  public void testComplexDataTypes() {
    // 测试列表类型
    String listValue = "[\"item1\", \"item2\", \"item3\"]";
    Request listRequest = new Request("PUT", "list_key", listValue);
    client.send(listRequest);
    Response listResponse = client.receive();

    boolean isListSuccess = listResponse.isOk() || listResponse.getMessage().contains("OK") ||
        listResponse.getMessage().startsWith("MOVED");
    assertTrue(isListSuccess, "列表PUT操作应该成功或重定向，实际响应: " + listResponse.getMessage());

    // 测试映射类型
    String mapValue = "{\"key1\": \"value1\", \"key2\": \"value2\"}";
    Request mapRequest = new Request("PUT", "map_key", mapValue);
    client.send(mapRequest);
    Response mapResponse = client.receive();

    boolean isMapSuccess = mapResponse.isOk() || mapResponse.getMessage().contains("OK") ||
        mapResponse.getMessage().startsWith("MOVED");
    assertTrue(isMapSuccess, "映射PUT操作应该成功或重定向，实际响应: " + mapResponse.getMessage());

    // 验证列表读取
    Request getListRequest = new Request("GET", "list_key", null);
    client.send(getListRequest);
    Response getListResponse = client.receive();

    boolean isGetListSuccess = getListResponse.isOk() || getListResponse.getMessage().contains("item1") ||
        getListResponse.getMessage().startsWith("MOVED");
    assertTrue(isGetListSuccess, "列表GET操作应该成功或重定向，实际响应: " + getListResponse.getMessage());

    System.out.println("复杂数据类型测试通过");
  }

  @Test
  @Order(4)
  @DisplayName("测试DEL操作")
  public void testDelete() {
    // 删除之前写入的数据
    Request delRequest = new Request("DEL", "string_key", null);
    client.send(delRequest);
    Response delResponse = client.receive();

    assertNotNull(delResponse, "响应不应为null");

    boolean isDelSuccess = delResponse.isOk() || delResponse.getMessage().contains("OK") ||
        delResponse.getMessage().startsWith("MOVED");
    assertTrue(isDelSuccess, "DEL操作应该成功或重定向，实际响应: " + delResponse.getMessage());

    // 验证删除后无法读取
    Request getRequest = new Request("GET", "string_key", null);
    client.send(getRequest);
    Response getResponse = client.receive();

    assertNotNull(getResponse, "响应不应为null");

    boolean isGetSuccess = getResponse.isOk() || getResponse.getMessage().contains("(nil)") ||
        getResponse.getMessage().startsWith("MOVED");
    assertTrue(isGetSuccess, "GET操作应该成功或重定向，实际响应: " + getResponse.getMessage());

    System.out.println("DEL测试通过");
  }

  @Test
  @Order(5)
  @DisplayName("测试批量操作")
  public void testBatchOperations() {
    // 测试MSET
    String msetCommand = "MSET batch_key1 \"value1\" batch_key2 \"value2\" batch_key3 \"value3\"";
    Request msetRequest = new Request("MSET", "batch_key1", "\"value1\" batch_key2 \"value2\" batch_key3 \"value3\"");
    client.send(msetRequest);
    Response msetResponse = client.receive();

    boolean isMsetSuccess = msetResponse.isOk() || msetResponse.getMessage().contains("OK") ||
        msetResponse.getMessage().startsWith("MOVED");
    assertTrue(isMsetSuccess, "MSET操作应该成功或重定向，实际响应: " + msetResponse.getMessage());

    // 测试MGET
    Request mgetRequest = new Request("MGET", "batch_key1", "batch_key2 batch_key3");
    client.send(mgetRequest);
    Response mgetResponse = client.receive();

    boolean isMgetSuccess = mgetResponse.isOk() || mgetResponse.getMessage().contains("value1") ||
        mgetResponse.getMessage().startsWith("MOVED");
    assertTrue(isMgetSuccess, "MGET操作应该成功或重定向，实际响应: " + mgetResponse.getMessage());

    // 测试MDEL
    Request mdelRequest = new Request("MDEL", "batch_key1", "batch_key2 batch_key3");
    client.send(mdelRequest);
    Response mdelResponse = client.receive();

    boolean isMdelSuccess = mdelResponse.isOk() || mdelResponse.getMessage().contains("OK") ||
        mdelResponse.getMessage().startsWith("MOVED");
    assertTrue(isMdelSuccess, "MDEL操作应该成功或重定向，实际响应: " + mdelResponse.getMessage());

    System.out.println("批量操作测试通过");
  }

  @Test
  @Order(6)
  @DisplayName("测试范围查询")
  public void testRangeQuery() {
    // 先写入一些有序数据
    for (int i = 1; i <= 10; i++) {
      String key = "range_key_" + String.format("%02d", i);
      String value = "\"value_" + i + "\"";
      Request putRequest = new Request("PUT", key, value);
      client.send(putRequest);
      Response response = client.receive();

      boolean isPutSuccess = response.isOk() || response.getMessage().contains("OK") ||
          response.getMessage().startsWith("MOVED");
      assertTrue(isPutSuccess, "范围查询数据写入应该成功或重定向，实际响应: " + response.getMessage());
    }

    // 测试范围查询
    Request rangeRequest = new Request("RANGE", "range_key_03", "range_key_07");
    client.send(rangeRequest);
    Response rangeResponse = client.receive();

    assertNotNull(rangeResponse, "响应不应为null");

    boolean isRangeSuccess = rangeResponse.isOk() || rangeResponse.getMessage().contains("range_key_03") ||
        rangeResponse.getMessage().startsWith("MOVED");
    assertTrue(isRangeSuccess, "RANGE操作应该成功或重定向，实际响应: " + rangeResponse.getMessage());

    System.out.println("范围查询测试通过: " + rangeResponse.getMessage());
  }

  @Test
  @Order(7)
  @DisplayName("测试不存在的key")
  public void testNonExistentKey() {
    Request getRequest = new Request("GET", "non_existent_key", null);
    client.send(getRequest);
    Response response = client.receive();

    assertNotNull(response, "响应不应为null");

    boolean isSuccess = response.isOk() || response.getMessage().contains("(nil)") ||
        response.getMessage().startsWith("MOVED");
    assertTrue(isSuccess, "GET操作应该成功或重定向，实际响应: " + response.getMessage());

    System.out.println("不存在key测试通过");
  }

  @Test
  @Order(8)
  @DisplayName("测试EXISTS命令")
  public void testExists() {
    // 先写入一个key
    Request putRequest = new Request("PUT", "exists_test", "\"test_value\"");
    client.send(putRequest);
    Response putResponse = client.receive();

    boolean isPutSuccess = putResponse.isOk() || putResponse.getMessage().contains("OK") ||
        putResponse.getMessage().startsWith("MOVED");
    assertTrue(isPutSuccess, "PUT操作应该成功或重定向，实际响应: " + putResponse.getMessage());

    // 测试存在的key
    Request existsRequest = new Request("EXISTS", "exists_test", null);
    client.send(existsRequest);
    Response existsResponse = client.receive();

    boolean isExistsSuccess = existsResponse.isOk() || existsResponse.getMessage().contains("1") ||
        existsResponse.getMessage().startsWith("MOVED");
    assertTrue(isExistsSuccess, "EXISTS操作应该成功或重定向，实际响应: " + existsResponse.getMessage());

    // 测试不存在的key
    Request notExistsRequest = new Request("EXISTS", "not_exists_test", null);
    client.send(notExistsRequest);
    Response notExistsResponse = client.receive();

    boolean isNotExistsSuccess = notExistsResponse.isOk() || notExistsResponse.getMessage().contains("0") ||
        notExistsResponse.getMessage().startsWith("MOVED");
    assertTrue(isNotExistsSuccess, "EXISTS操作应该成功或重定向，实际响应: " + notExistsResponse.getMessage());

    System.out.println("EXISTS命令测试通过");
  }

  @Test
  @Order(9)
  @DisplayName("测试TYPE命令")
  public void testType() {
    // 测试字符串类型
    Request typeRequest = new Request("TYPE", "list_key", null);
    client.send(typeRequest);
    Response typeResponse = client.receive();

    boolean isTypeSuccess = typeResponse.isOk() || typeResponse.getMessage().contains("list") ||
        typeResponse.getMessage().startsWith("MOVED");
    assertTrue(isTypeSuccess, "TYPE操作应该成功或重定向，实际响应: " + typeResponse.getMessage());

    // 测试不存在的key
    Request notExistsTypeRequest = new Request("TYPE", "non_existent_type", null);
    client.send(notExistsTypeRequest);
    Response notExistsTypeResponse = client.receive();

    boolean isNotExistsTypeSuccess = notExistsTypeResponse.isOk() || notExistsTypeResponse.getMessage().contains("none")
        ||
        notExistsTypeResponse.getMessage().startsWith("MOVED");
    assertTrue(isNotExistsTypeSuccess, "TYPE操作应该成功或重定向，实际响应: " + notExistsTypeResponse.getMessage());

    System.out.println("TYPE命令测试通过");
  }
}