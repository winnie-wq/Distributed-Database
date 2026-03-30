package cwydbdemo.util;

public class CRC16Util {
    public static int getSlot(String key) {
        return crc16(key.getBytes()) % 16384;
    }

    public static int crc16(byte[] buffer) {
        int crc = 0x0000;
        for (byte b : buffer) {
            crc = ((crc >>> 8) | (crc << 8)) & 0xffff;
            crc ^= (b & 0xff);
            crc ^= ((crc & 0xff) >> 4);
            crc ^= (crc << 12) & 0xffff;
            crc ^= ((crc & 0xFF) << 5) & 0xffff;
        }
        return crc & 0xffff;
    }
}
