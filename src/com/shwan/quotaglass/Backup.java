package com.shwan.quotaglass;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.EditText;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.util.Map;

final class Backup {

    final MainActivity a;

    String password;

    boolean restore;

    static volatile boolean running;

    static String pendingResult;

    static boolean pendingRestore, pendingLanguage;

    static WeakReference<MainActivity> observer = new WeakReference<>(null);

    static void consume(MainActivity activity) {
        observer = new WeakReference<>(activity);
        if (pendingRestore) {
            boolean language = pendingLanguage;
            pendingRestore = pendingLanguage = false;
            UiStrings.restored(activity, language);
            Surfaces.refresh(activity);
            return;
        }
        if (pendingResult != null) {
            String text = pendingResult;
            pendingResult = null;
            activity.info("备份与恢复", text);
        }
    }

    Backup(MainActivity a) {
        this.a = a;
    }

    void start(boolean read) {
        if (running) {
            a.toast("备份与恢复正在执行");
            return;
        }
        restore = read;
        passwordDialog(null);
    }

    void resume(Uri uri, boolean read) {
        restore = read;
        passwordDialog(uri);
    }

    void passwordDialog(Uri uri) {
        EditText input = new EditText(a);
        input.setHint(UiStrings.t(a, restore ? "至少8位密码，恢复时需要输入" : "至少12位密码，恢复时需要输入"));
        input.setInputType(129);
        input.setPadding(a.dp(24), a.dp(12), a.dp(24), a.dp(12));
        AlertDialog dialog =
                a.dialogBuilder()
                        .setTitle(restore ? "恢复加密备份" : "备份配置与登录会话")
                        .setMessage("请记住备份密码。登录会话过期后仍需重新登录。")
                        .setView(input)
                        .setNegativeButton("取消", null)
                        .setPositiveButton("继续", null)
                        .create();
        UiStyle.prepare(dialog);
        dialog.setOnShowListener(
                d ->
                        UiHaptics.bind(
                                dialog.getButton(-1),
                                v -> {
                                    if (input.getText().length() < (restore ? 8 : 12)) {
                                        UiHaptics.reject(v);
                                        input.setError(
                                                UiStrings.t(a, restore ? "密码至少8位" : "密码至少12位"));
                                        return;
                                    }
                                    password = input.getText().toString();
                                    dialog.dismiss();
                                    if (uri != null) {
                                        result(uri);
                                        return;
                                    }
                                    Intent intent =
                                            new Intent(
                                                            restore
                                                                    ? Intent.ACTION_OPEN_DOCUMENT
                                                                    : Intent.ACTION_CREATE_DOCUMENT)
                                                    .setType("application/octet-stream")
                                                    .addCategory(Intent.CATEGORY_OPENABLE);
                                    if (!restore)
                                        intent.putExtra(Intent.EXTRA_TITLE, "quota-backup.qgb");
                                    a.startActivityForResult(
                                            intent,
                                            restore
                                                    ? RequestCodes.IMPORT_BACKUP
                                                    : RequestCodes.EXPORT_BACKUP);
                                }));
        dialog.show();
    }

    void result(Uri uri) {
        if (password == null || running) return;
        if (restore) {
            UiStyle.show(
                    a.dialogBuilder()
                            .setTitle("覆盖恢复配置？")
                            .setMessage(
                                    "将覆盖备份内已有的设置，并可能替换登录会话。未包含在备份中的设置保持原值。额度缓存不在备份中，恢复后请刷新确认账户与额度。")
                            .setNegativeButton("取消", (d, w) -> password = null)
                            .setPositiveButton("覆盖恢复", (d, w) -> performResult(uri)));
        } else performResult(uri);
    }

    void performResult(Uri uri) {
        if (password == null || running) return;
        running = true;
        a.toast("备份与恢复正在执行");
        new Thread(
                        () -> {
                            String msg;
                            boolean restored = false, restoredLanguage = false;
                            try {
                                if (restore) {
                                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                                    try (InputStream in =
                                            a.getContentResolver().openInputStream(uri)) {
                                        byte[] b = new byte[4096];
                                        int n;
                                        while ((n = in.read(b)) != -1) {
                                            if (out.size() + n > 65536) throw new Exception();
                                            out.write(b, 0, n);
                                        }
                                    }
                                    JSONObject envelope = new JSONObject(out.toString("UTF-8"));
                                    JSONObject data = BackupEnvelope.decrypt(envelope, password);
                                    BackupRestore.apply(a.getApplicationContext(), data);
                                    restored = true;
                                    restoredLanguage =
                                            data.getJSONObject("config")
                                                    .has(PreferenceKeys.LANGUAGE);
                                    ScheduleReceiver.plan(a);
                                    msg = "配置已恢复；登录会话是否有效，请刷新额度确认。";
                                } else {
                                    JSONObject config = new JSONObject();
                                    for (Map.Entry<String, ?> entry :
                                            Store.p(a).getAll().entrySet())
                                        if (allowed(entry.getKey()))
                                            config.put(entry.getKey(), entry.getValue());
                                    JSONObject data =
                                            new JSONObject().put("format", 1).put("config", config);
                                    if (Vault.connected(a)) data.put("token", Vault.get(a));
                                    JSONObject envelope = BackupEnvelope.encrypt(data, password);
                                    try (OutputStream out =
                                            a.getContentResolver().openOutputStream(uri, "wt")) {
                                        out.write(envelope.toString().getBytes("UTF-8"));
                                    }
                                    msg = "加密备份已保存，可在重装后导入。";
                                }
                            } catch (Exception e) {
                                msg = restore ? "恢复失败：密码错误或备份文件无效。" : "备份失败，请重新选择保存位置。";
                            }
                            password = null;
                            final String text = msg;
                            final boolean didRestore = restored,
                                    includesLanguage = restoredLanguage;
                            a.runOnUiThread(
                                    () -> {
                                        running = false;
                                        pendingResult = text;
                                        pendingRestore = didRestore;
                                        pendingLanguage = includesLanguage;
                                        Surfaces.refresh(a.getApplicationContext());
                                        MainActivity current = observer.get();
                                        if (current == null
                                                || !current.presentationActive
                                                || current.isFinishing()
                                                || current.isDestroyed()) return;
                                        consume(current);
                                        if (!didRestore) current.render();
                                    });
                        },
                        "quota-backup")
                .start();
    }

    static boolean allowed(String k) {
        return BackupConfig.allowed(k);
    }
}
