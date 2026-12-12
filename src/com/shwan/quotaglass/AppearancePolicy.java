package com.shwan.quotaglass;

/** Pure presentation policy: availability is not a performance recommendation. */
final class AppearancePolicy {

    static final int CLEAR = 0, BLUR = 1, LENS = 2;

    static int manual(int value) {
        return Math.max(0, Math.min(2, value));
    }

    static final class Config {

        final int material, path;

        final boolean automatic;

        Config(int material, int path, boolean automatic) {
            this.material = material;
            this.path = path;
            this.automatic = automatic;
        }
    }

    static Config resolve(
            boolean automatic, int manual, int api, boolean lensFailed, boolean samplingFailed) {
        // Keep the established appearance on unknown devices. Do not rank the three materials.
        int material = automatic ? 0 : manual(manual);
        int path = samplingFailed ? CLEAR : material == 0 && api >= 33 && !lensFailed ? LENS : BLUR;
        return new Config(material, path, automatic);
    }
}
