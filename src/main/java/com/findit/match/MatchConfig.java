package com.findit.match;

/**
 * Pattern: Singleton - holds the match threshold and the four score weights exactly once for the whole application.
 * An enum constant is the simplest thread-safe singleton in Java: the JVM guarantees a single instance, and the
 * volatile settings reference makes the one-time load at startup visible to every thread.
 * (Spring beans are singleton-scoped too, but this class is an explicit, framework-independent singleton that the
 * scoring code reads directly.)
 */
public enum MatchConfig {
    INSTANCE;

    /** Immutable snapshot of the configuration. */
    public record Settings(int threshold, int categoryWeight, int locationWeight, int keywordWeight, int dateWeight) {

        public static Settings defaults() {
            return new Settings(60, 30, 25, 30, 15);
        }
    }

    private volatile Settings settings = Settings.defaults();

    /** Called once at startup by {@link MatchConfigLoader} with the values from application.yml. */
    public void load(Settings newSettings) {
        this.settings = newSettings;
    }

    public int getThreshold() {
        return settings.threshold();
    }

    public int getCategoryWeight() {
        return settings.categoryWeight();
    }

    public int getLocationWeight() {
        return settings.locationWeight();
    }

    public int getKeywordWeight() {
        return settings.keywordWeight();
    }

    public int getDateWeight() {
        return settings.dateWeight();
    }
}
