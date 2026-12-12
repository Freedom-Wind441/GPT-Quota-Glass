package android.content;
public abstract class Context {
    public static final int MODE_PRIVATE = 0;
    public java.io.File getNoBackupFilesDir() { return new java.io.File("build/fixture-no-backup"); }
    public abstract SharedPreferences getSharedPreferences(String name, int mode);
}
