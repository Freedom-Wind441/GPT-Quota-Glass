package android.content;

import java.util.*;

public class SharedPreferences {
    Map<String, Object> m = new HashMap<>();

    public int getInt(String k, int d) {
        return (Integer) m.getOrDefault(k, d);
    }

    public long getLong(String k, long d) {
        return (Long) m.getOrDefault(k, d);
    }

    public float getFloat(String k, float d) {
        return (Float) m.getOrDefault(k, d);
    }

    public boolean getBoolean(String k, boolean d) {
        return (Boolean) m.getOrDefault(k, d);
    }

    public String getString(String k, String d) {
        return (String) m.getOrDefault(k, d);
    }

    public boolean contains(String k) {
        return m.containsKey(k);
    }

    public Map<String, ?> getAll() {
        return new HashMap<String, Object>(m);
    }

    public Editor edit() {
        return new Editor();
    }

    public class Editor {
        public Editor putInt(String k, int v) {
            m.put(k, v);
            return this;
        }

        public Editor putLong(String k, long v) {
            m.put(k, v);
            return this;
        }

        public Editor putFloat(String k, float v) {
            m.put(k, v);
            return this;
        }

        public Editor putString(String k, String v) {
            m.put(k, v);
            return this;
        }

        public Editor putBoolean(String k, boolean v) {
            m.put(k, v);
            return this;
        }

        public Editor remove(String k) {
            m.remove(k);
            return this;
        }

        public void apply() {}

        public boolean commit() { return true; }
    }
}
