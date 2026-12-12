package android.content;

public class Context {
    public int mode = 0, style = 0, seed = 1;
    public boolean fail = false, reapplyFail = false;
    public int font, material, transparency=50, frames;
    public double remaining=.18;
    public boolean error, unknown, framed;
    public final SharedPreferences prefs = new SharedPreferences();

    public android.content.res.Resources getResources() {
        return new android.content.res.Resources();
    }
}
