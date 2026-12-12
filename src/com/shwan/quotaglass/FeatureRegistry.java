package com.shwan.quotaglass;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable registration; duplicate ids/routes fail at composition, before any UI or side effect.
 */
public final class FeatureRegistry {

    private final List<FeatureModule> modules;

    public FeatureRegistry(List<FeatureModule> modules) {
        Set<String> ids = new HashSet<>();
        Set<Integer> routes = new HashSet<>();
        List<FeatureModule> copy = new ArrayList<>();
        for (FeatureModule module : modules) {
            Objects.requireNonNull(module);
            int route = module.route();
            if (!module.id().matches("[a-z][a-z0-9_.-]{0,63}")
                    || !ids.add(module.id())
                    || !routes.add(route)
                    || !(route >= 1000 || route >= 5 && route <= 7)
                    || module.title() == null
                    || module.title().isEmpty()
                    || module.placement() == null)
                throw new IllegalArgumentException("Invalid or duplicate feature registration");
            copy.add(module);
        }
        this.modules = Collections.unmodifiableList(copy);
    }

    public FeatureModule route(int route) {
        for (FeatureModule module : modules) if (module.route() == route) return module;
        return null;
    }

    public List<FeatureModule> available(FeatureModule.Placement placement, DeviceProfile profile) {
        List<FeatureModule> result = new ArrayList<>();
        for (FeatureModule module : modules)
            if (module.placement() == placement && module.available(profile)) result.add(module);
        return Collections.unmodifiableList(result);
    }
}
