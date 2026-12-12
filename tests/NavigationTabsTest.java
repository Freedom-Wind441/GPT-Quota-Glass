package com.shwan.quotaglass;
public class NavigationTabsTest {
    public static void main(String[] args) {
        for (int i = 0; i < NavigationTabs.COUNT; i++)
            if (NavigationTabs.restore(NavigationTabs.key(i), 0) != i) throw new AssertionError("roundtrip");
        if (NavigationTabs.restore(null, 2) != NavigationTabs.SETTINGS
                || NavigationTabs.restore(null, 1) != NavigationTabs.RECORDS
                || NavigationTabs.restore(null, 7) != NavigationTabs.QUOTA
                || NavigationTabs.restore("invalid", 2) != NavigationTabs.QUOTA)
            throw new AssertionError("saved state migration");
        System.out.println("PASS Navigation identities and legacy Settings migration");
    }
}
