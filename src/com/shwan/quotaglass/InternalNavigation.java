package com.shwan.quotaglass;

import android.content.Context;
import android.content.Intent;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.channels.FileLock;
import java.util.UUID;

/**
 * Notification actions carry a private nonce. The exported launcher rejects forged custom actions.
 */
final class InternalNavigation {

    private static final String EXTRA = "internal_navigation_nonce", FILE = "navigation-v1.txt";

    private static synchronized String nonce(Context context) {
        String current = SnapshotFile.read(context, FILE);
        if (!current.isEmpty()) return current;
        try (FileOutputStream stream =
                        new FileOutputStream(
                                new File(context.getNoBackupFilesDir(), "navigation.lock"));
                FileLock lock = stream.getChannel().lock()) {
            if (!lock.isValid()) throw new IllegalStateException("Navigation lock");
            current = SnapshotFile.read(context, FILE);
            if (current.isEmpty()) {
                current = UUID.randomUUID().toString();
                SnapshotFile.write(context, FILE, current);
            }
            return current;
        } catch (IOException failure) {
            throw new IllegalStateException("Private navigation unavailable", failure);
        }
    }

    static Intent authorize(Context context, Intent intent) {
        return intent.putExtra(EXTRA, nonce(context));
    }

    static boolean accepts(Context context, Intent intent) {
        return intent != null && nonce(context).equals(intent.getStringExtra(EXTRA));
    }

    private InternalNavigation() {}
}
