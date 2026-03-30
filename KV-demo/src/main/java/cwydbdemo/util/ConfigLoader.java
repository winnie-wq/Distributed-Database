package cwydbdemo.util;

import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Properties;

public class ConfigLoader {
    private static Properties props = new Properties();

    static {
        try {
            // 优先读取 JVM 参数指定的配置文件
            String configFile = System.getProperty("config.file", "src/main/resources/config/config.properties");
            try (InputStream in = new FileInputStream(configFile)) {
                props.load(in);
            }
        } catch (Exception e) {
            System.err.println("加载配置文件失败: " + e.getMessage());
        }
    }

    public static String get(String key) {
        return props.getProperty(key);
    }

    public static int getInt(String key) {
        return Integer.parseInt(props.getProperty(key));
    }
}
