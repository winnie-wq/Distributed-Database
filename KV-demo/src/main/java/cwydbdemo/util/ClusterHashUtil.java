package cwydbdemo.util;

import java.util.zip.CRC32;
import java.util.zip.Checksum;

public class ClusterHashUtil {
    private static final int SLOT_COUNT = 16384;

    public static int getSlot(String key) {
        return CRC16.crc16(key.getBytes()) % SLOT_COUNT;
    }

    // 内部类实现 Redis 使用的 CRC16 算法
    public static class CRC16 {
        private static final int[] table = new int[256];
        static {
            for (int i = 0; i < 256; i++) {
                int crc = i << 8;
                for (int j = 0; j < 8; j++) {
                    if ((crc & 0x8000) != 0) {
                        crc = (crc << 1) ^ 0x1021;
                    } else {
                        crc = crc << 1;
                    }
                }
                table[i] = crc & 0xffff;
            }
        }

        public static int crc16(byte[] buffer) {
            int crc = 0;
            for (byte b : buffer) {
                crc = ((crc << 8) ^ table[((crc >> 8) ^ b) & 0xff]) & 0xffff;
            }
            return crc;
        }
    }
}
