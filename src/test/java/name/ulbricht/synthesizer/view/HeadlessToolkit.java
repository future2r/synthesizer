package name.ulbricht.synthesizer.view;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;

/// Runs the JavaFX toolkit without a display, for tests that create controls.
public final class HeadlessToolkit {

    static {
        System.setProperty("glass.platform", "Headless");
        System.setProperty("prism.order", "sw");
        Platform.startup(() -> {
        });
        // The toolkit has to outlive the windows of the tests
        Platform.setImplicitExit(false);
    }

    /// Something to do on the JavaFX application thread.
    @FunctionalInterface
    public interface Action {

        /// Does it.
        ///
        /// @throws Exception if it fails
        void run() throws Exception;
    }

    private HeadlessToolkit() {
    }

    /// Runs an action without a result on the JavaFX application thread and waits for it.
    ///
    /// @param action the action
    /// @throws Exception if the action fails or does not end in time
    public static void run(final Action action) throws Exception {
        call(() -> {
            action.run();
            return null;
        });
    }

    /// Runs an action with a result on the JavaFX application thread and waits for it.
    ///
    /// @param <T>    the type of the result
    /// @param action the action
    /// @return the result of the action
    /// @throws Exception if the action fails or does not end in time
    public static <T> T call(final Callable<T> action) throws Exception {
        final var result = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try {
                result.complete(action.call());
            } catch (final Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result.get(60, TimeUnit.SECONDS);
    }
}
