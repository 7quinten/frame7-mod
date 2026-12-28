package q.frame7;

import java.util.Arrays;
import org.lwjgl.system.MemoryUtil;

enum KeyPacking {
    BOX, ENTITY, TEXT, GENERAL;

    static KeyPacking forLayout(KeyShaders.Layout l) {
        if (l.sourceBytes == 96 && Arrays.equals(l.from, new int[]{0, 16, 32})
            && Arrays.equals(l.size, new int[]{16, 16, 16}) && Arrays.equals(l.rest, new int[]{48, 96})) {
            return BOX;
        }
        if (l.sourceBytes == 36 && Arrays.equals(l.from, new int[]{0, 32})
            && Arrays.equals(l.size, new int[]{12, 4}) && Arrays.equals(l.rest, new int[]{12, 32})) {
            return ENTITY;
        }
        if (l.sourceBytes == 28 && Arrays.equals(l.from, new int[]{0})
            && Arrays.equals(l.size, new int[]{12}) && Arrays.equals(l.rest, new int[]{12, 28})) {
            return TEXT;
        }
        return GENERAL;
    }

    static void writeFacing(KeyShaders.Layout l, long to, long src, int count, int slot,
                            int tag, int ownerAndLevel, boolean fresh, float x, float y, float z) {
        int pivot = l.pivotAt(slot);
        for (int i = 0; i < count; i++, to += l.bytes, src += l.sourceBytes) {
            MemoryUtil.memCopy(src, to, l.sourceBytes);
            MemoryUtil.memPutFloat(to + pivot, x);
            MemoryUtil.memPutFloat(to + pivot + 4, y);
            MemoryUtil.memPutFloat(to + pivot + 8, z);
            long tags = to + l.tags;
            if (fresh) MemoryUtil.memPutLong(tags, -1L);
            MemoryUtil.memPutShort(tags + slot * 2L, (short) tag);
            MemoryUtil.memPutShort(tags + 6, (short) ownerAndLevel);
        }
    }

    static void write(KeyShaders.Layout l, long to, long src, int count, int slot,
                      int tag, int ownerAndLevel, boolean fresh, boolean fast) {
        int[] dst = slot == 0 ? l.from : slot == 1 ? l.slot1 : l.slot2;
        KeyPacking path = fast ? l.packing : GENERAL;
        for (int i = 0; i < count; i++, to += l.bytes, src += l.sourceBytes) {
            switch (path) {
                case BOX -> {
                    if (slot == 0) {
                        MemoryUtil.memCopy(src, to, 96);
                    } else {
                        MemoryUtil.memCopy(src, to + dst[0], 16);
                        MemoryUtil.memCopy(src + 16, to + dst[1], 16);
                        MemoryUtil.memCopy(src + 32, to + dst[2], 16);
                        MemoryUtil.memCopy(src + 48, to + 48, 48);
                    }
                }
                case ENTITY -> {
                    if (slot == 0) {
                        MemoryUtil.memCopy(src, to, 36);
                    } else {
                        MemoryUtil.memCopy(src, to + dst[0], 12);
                        MemoryUtil.memCopy(src + 12, to + 12, 20);
                        MemoryUtil.memPutInt(to + dst[1], MemoryUtil.memGetInt(src + 32));
                    }
                }
                case TEXT -> {
                    if (slot == 0) {
                        MemoryUtil.memCopy(src, to, 28);
                    } else {
                        MemoryUtil.memCopy(src, to + dst[0], 12);
                        MemoryUtil.memCopy(src + 12, to + 12, 16);
                    }
                }
                case GENERAL -> {
                    for (int v = 0; v < l.from.length; v++) {
                        MemoryUtil.memCopy(src + l.from[v], to + dst[v], l.size[v]);
                    }
                    for (int r = 0; r < l.rest.length; r += 2) {
                        MemoryUtil.memCopy(src + l.rest[r], to + l.rest[r], l.rest[r + 1] - l.rest[r]);
                    }
                }
            }
            long tags = to + l.tags;
            if (fresh) MemoryUtil.memPutLong(tags, -1L);
            MemoryUtil.memPutShort(tags + slot * 2L, (short) tag);
            MemoryUtil.memPutShort(tags + 6, (short) ownerAndLevel);
        }
    }
}
