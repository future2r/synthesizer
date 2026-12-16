package name.ulbricht.synthesizer;

import java.util.ResourceBundle;

/// Gives access to the localized texts of the application.
///
/// FXML resolves its own texts through the `%key` syntax, so this class is only needed where a text is
/// built in code, such as note names, the items of a choice box and the captions drawn on a canvas.
public final class Messages {

    /// Base name of the resource bundle holding the localized texts.
    private static final String BUNDLE_NAME = "name.ulbricht.synthesizer.i18n.messages";

    /// Prevents instantiation of this utility class.
    private Messages() {
        // Nothing to do
    }

    /// {@return the resource bundle for the current default locale}
    ///
    /// The bundle is looked up on every call rather than kept in a static field, because
    /// [ResourceBundle#getBundle(String)] evaluates the default locale at call time. A locale that changes
    /// after the class was loaded therefore takes effect, which is what the tests rely on.
    /// The lookup itself is cheap, because [ResourceBundle] caches the bundle internally.
    public static ResourceBundle getBundle() {
        return ResourceBundle.getBundle(BUNDLE_NAME);
    }

    /// Returns the localized text for the given key.
    ///
    /// @param key the key of the text
    /// @return the localized text
    /// @throws java.util.MissingResourceException if the key is not defined
    public static String getString(final String key) {
        return getBundle().getString(key);
    }
}
