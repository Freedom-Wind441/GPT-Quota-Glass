package android.content;

public class Context {
    SharedPreferences p = new SharedPreferences();

    public SharedPreferences getSharedPreferences(String n, int m) {
        return p;
    }

    public android.content.res.Resources getResources() {
        return new android.content.res.Resources();
    }
}
