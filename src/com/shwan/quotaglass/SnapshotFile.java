package com.shwan.quotaglass;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** One writer per channel; private snapshots are atomically replaced and size bounded. */
final class SnapshotFile {

    static String read(Context c, String name) {
        File file = new File(c.getNoBackupFilesDir(), name);
        if (!file.exists()) return "";
        try {
            if (file.length() > 262144) throw new IOException("snapshot size");
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException | SecurityException error) {
            Diagnostics.failure("snapshot-read", error);
            return "";
        }
    }

    static void write(Context c, String name, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 262144) throw new IOException("snapshot size");
        File file = new File(c.getNoBackupFilesDir(), name),
                temporary = File.createTempFile(name, ".tmp", file.getParentFile());
        try {
            try (FileOutputStream out = new FileOutputStream(temporary)) {
                out.write(bytes);
                out.getFD().sync();
            }
            Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary.toPath());
        }
    }

    private SnapshotFile() {}
}
