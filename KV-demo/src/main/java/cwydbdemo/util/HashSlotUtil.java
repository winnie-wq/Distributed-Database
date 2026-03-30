package cwydbdemo.util;

import java.util.zip.CRC32;

public class HashSlotUtil {
    private static final int SLOT_COUNT = 16384;

    public static int getSlot(String key) {
        CRC32 crc = new CRC32();
        crc.update(key.getBytes());
        long hash = crc.getValue();
        return (int) (hash % SLOT_COUNT);
    }
}
