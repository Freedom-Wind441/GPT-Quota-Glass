package android.content;

public class SharedPreferences {
    public interface OnSharedPreferenceChangeListener {
        void onSharedPreferenceChanged(SharedPreferences p, String key);
    }

    public int listeners;
    public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { listeners++; }

    public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { listeners--; }
}
