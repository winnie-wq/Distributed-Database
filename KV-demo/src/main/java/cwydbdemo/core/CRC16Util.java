package cwydbdemo.core;
//CRC16 哈希函数并计算 Slot

public class CRC16Util {
    private static final int[] TABLE = new int[256];

    static {
        for (int i = 0; i < 256; i++) {
            int crc = i << 8;
            for (int j = 0; j < 8; j++) {
                crc = (crc << 1) ^ ((crc & 0x8000) != 0 ? 0x1021 : 0);
            }
            TABLE[i] = crc & 0xffff;
        }
    }

    public static int getSlot(String key) {
        int crc = 0x0000;
        for (char ch : key.toCharArray()) {
            crc = ((crc << 8) ^ TABLE[((crc >>> 8) ^ ch) & 0xff]) & 0xffff;
        }
        return crc % 16384;
    }
}
