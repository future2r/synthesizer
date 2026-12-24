package name.ulbricht.synthesizer.view;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Window;

/// Tells controls when their window loses the focus.
///
/// Another window that takes over in the middle of a drag may also take the release of the button or the
/// finger, so a control that waits for it would never stop.
final class WindowFocus {

    private WindowFocus() {
    }

    /// Runs an action whenever the window of a node loses the focus, or the node loses its window.
    ///
    /// @param node   the node
    /// @param action the action
    static void onLost(final Node node, final Runnable action) {
        node.sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::focusedProperty).orElse(false)
                .addListener((_, _, focused) -> {
                    if (!focused) {
                        action.run();
                    }
                });
    }
}
