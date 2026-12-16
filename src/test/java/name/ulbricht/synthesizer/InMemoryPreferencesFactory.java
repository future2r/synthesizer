package name.ulbricht.synthesizer;

import java.util.prefs.Preferences;
import java.util.prefs.PreferencesFactory;

/// Keeps the preferences in memory, so that the tests neither read nor change the settings of the user.
/// Activated with `-Djava.util.prefs.PreferencesFactory` (see `test.jvm.options` in the POM).
public final class InMemoryPreferencesFactory implements PreferencesFactory {

    private static Preferences userRoot = new InMemoryPreferences(null, "");
    private static Preferences systemRoot = new InMemoryPreferences(null, "");

    /// Created by [Preferences] through reflection.
    public InMemoryPreferencesFactory() {
    }

    @Override
    public Preferences userRoot() {
        return userRoot;
    }

    @Override
    public Preferences systemRoot() {
        return systemRoot;
    }

    /// Replaces both trees with empty ones, so that a test starts without stored settings.
    public static void reset() {
        userRoot = new InMemoryPreferences(null, "");
        systemRoot = new InMemoryPreferences(null, "");
    }
}
