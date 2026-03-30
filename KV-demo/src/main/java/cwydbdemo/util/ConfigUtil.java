package cwydbdemo.util;

import java.io.IOException;
import java.util.Properties;

public class ConfigUtil {
    public static Properties load(String fileName) throws IOException {
        Properties props = new Properties();
        props.load(ConfigUtil.class.getClassLoader().getResourceAsStream(fileName));
        return props;
    }
}