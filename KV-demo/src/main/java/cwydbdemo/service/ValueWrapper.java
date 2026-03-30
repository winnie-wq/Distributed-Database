package cwydbdemo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;

/**
 * 用于封装支持多类型的值，例如 String、List、Map，并实现 JSON 序列化/反序列化。
 */
public class ValueWrapper {
  private String type; // 如 string, list, map
  private Object value;
  private long timestamp; // 时间戳，用于合并判断新旧
  private boolean deleted = false; // 删除标记

  public ValueWrapper() {
  }

  public ValueWrapper(String type, Object value) {
    this.type = type;
    this.value = value;
    this.timestamp = System.currentTimeMillis(); // 默认构造时记录时间戳
  }

  public String getType() {
    return type;
  }

  public Object getValue() {
    return value;
  }

  public long getTimestamp() {
    return timestamp;
  }

  public boolean isDeleted() {
    return deleted;// 检查是否为墓碑标记
  }

  public void setType(String type) {
    this.type = type;
  }

  public void setValue(Object value) {
    this.value = value;
  }

  public void setTimestamp(long timestamp) {
    this.timestamp = timestamp;
  }

  public void setDeleted(boolean deleted) {
    this.deleted = deleted;
  }

  private static final ObjectMapper mapper = new ObjectMapper();

  public String toJson() throws Exception {
    return mapper.writeValueAsString(this);
  }

  public static ValueWrapper fromJson(String json) throws Exception {
    return mapper.readValue(json, ValueWrapper.class);
  }

  // 工厂方法：快速创建不同类型的 ValueWrapper
  public static ValueWrapper fromString(String str) {
    return new ValueWrapper("string", str);
  }

  public static ValueWrapper fromList(java.util.List<String> list) {
    return new ValueWrapper("list", list);
  }

  public static ValueWrapper fromMap(Map<String, String> map) {
    return new ValueWrapper("map", map);
  }

  // 创建一个墓碑，表示该 key 已被删除
  public static ValueWrapper tombstone(String key) {
    ValueWrapper tombstone = new ValueWrapper("tombstone", key);
    tombstone.setDeleted(true);
    return tombstone;
  }

  // 获取具体类型的值（带类型转换）
  public String asString() {
    if (!"string".equals(type))
      throw new IllegalStateException("Not a string value");
    return (String) value;
  }

  public java.util.List<String> asList() {
    if (!"list".equals(type))
      throw new IllegalStateException("Not a list value");
    return (java.util.List<String>) value;
  }

  public Map<String, String> asMap() {
    if (!"map".equals(type))
      throw new IllegalStateException("Not a map value");
    return (Map<String, String>) value;
  }

  @Override
  public String toString() {
    return "ValueWrapper{" +
        "type='" + type + '\'' +
        ", value=" + value +
        ", timestamp=" + timestamp +
        ", deleted=" + deleted +
        '}';
  }
}