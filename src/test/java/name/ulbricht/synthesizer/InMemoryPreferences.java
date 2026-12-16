package name.ulbricht.synthesizer;

import java.util.HashMap;
import java.util.Map;
import java.util.prefs.AbstractPreferences;

/// A preferences node that lives in memory only.
final class InMemoryPreferences extends AbstractPreferences {

    private final Map<String, String> values = new HashMap<>();

    /// Creates a node.
    ///
    /// @param parent the parent node, or `null` for a root node
    /// @param name   the name of this node
    InMemoryPreferences(final AbstractPreferences parent, final String name) {
        super(parent, name);
    }

    @Override
    protected void putSpi(final String key, final String value) {
        this.values.put(key, value);
    }

    @Override
    protected String getSpi(final String key) {
        return this.values.get(key);
    }

    @Override
    protected void removeSpi(final String key) {
        this.values.remove(key);
    }

    @Override
    protected String[] keysSpi() {
        return this.values.keySet().toArray(String[]::new);
    }

    @Override
    protected String[] childrenNamesSpi() {
        // AbstractPreferences keeps the created children itself; there are no others
        return new String[0];
    }

    @Override
    protected AbstractPreferences childSpi(final String name) {
        return new InMemoryPreferences(this, name);
    }

    @Override
    protected void removeNodeSpi() {
        this.values.clear();
    }

    @Override
    protected void flushSpi() {
        // nothing to write
    }

    @Override
    protected void syncSpi() {
        // nothing to read
    }
}
