package example;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.io.File;

public class GeneratePutDataFile {
    public static void main(String[] args) throws IOException {
        File dir = new File("data");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        BufferedWriter writer = new BufferedWriter(new FileWriter("data/bulk_put_1000.txt"));
        for (int i = 1; i <= 3500; i++) {
            String key = "user" + i;
            String value = String.format("{\"type\":\"string\",\"value\":\"User%d\"}", i);
            writer.write("PUT " + key + " " + value);
            writer.newLine();
        }
        writer.close();
        System.out.println("✅ 写入完成，文件路径：resources/bulk_put_1000.txt");
    }
}
