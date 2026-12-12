package com.shwan.quotaglass;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

final class MiWidgetSnapshot {

    private static final int MAGIC = 0x514d5731, PALETTE = 0x50414c31, LIMIT = 4096;
    final String firstTitle, firstValue, secondTitle, secondValue;

    final long observedAt;

    final boolean hasPalette;

    final int surface, foreground, muted;

    MiWidgetSnapshot(String a, String b, String c, String d, long t) {
        this(a, b, c, d, t, false, 0, 0, 0);
    }

    MiWidgetSnapshot(
            String a,
            String b,
            String c,
            String d,
            long t,
            int surface,
            int foreground,
            int muted) {
        this(a, b, c, d, t, true, surface, foreground, muted);
    }

    private MiWidgetSnapshot(
            String a,
            String b,
            String c,
            String d,
            long t,
            boolean hasPalette,
            int surface,
            int foreground,
            int muted) {
        firstTitle = a;
        firstValue = b;
        secondTitle = c;
        secondValue = d;
        observedAt = t;
        this.hasPalette = hasPalette;
        this.surface = surface;
        this.foreground = foreground;
        this.muted = muted;
    }

    byte[] encode() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(MAGIC);
        out.writeUTF(firstTitle);
        out.writeUTF(firstValue);
        out.writeUTF(secondTitle);
        out.writeUTF(secondValue);
        out.writeLong(observedAt);
        if (hasPalette) {
            out.writeInt(PALETTE);
            out.writeInt(surface);
            out.writeInt(foreground);
            out.writeInt(muted);
        }
        out.flush();
        if (bytes.size() > LIMIT) throw new IOException("snapshot too large");
        return bytes.toByteArray();
    }

    static MiWidgetSnapshot decode(byte[] b) {
        if (b == null || b.length > LIMIT || b.length < 12) return null;
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(b));
            if (in.readInt() != MAGIC) return null;
            String a = in.readUTF(), c = in.readUTF(), d = in.readUTF(), e = in.readUTF();
            long time = in.readLong();
            if (in.available() == 0) return new MiWidgetSnapshot(a, c, d, e, time);
            if (in.available() != 16 || in.readInt() != PALETTE) return null;
            return new MiWidgetSnapshot(a, c, d, e, time, in.readInt(), in.readInt(), in.readInt());
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
