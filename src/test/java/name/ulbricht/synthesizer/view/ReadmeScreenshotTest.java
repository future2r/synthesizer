package name.ulbricht.synthesizer.view;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.fxml.JavaFXBuilderFactory;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.TabPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import name.ulbricht.synthesizer.Messages;
import name.ulbricht.synthesizer.audio.AdditiveInstrument;
import name.ulbricht.synthesizer.audio.Synthesizer;
import name.ulbricht.synthesizer.audio.SynthesizerRendering;

/// Renders the picture at the top of `README.md` without opening a window or playing a sound:
/// `mvnw test -Dtest=ReadmeScreenshotTest -Dscreenshot=docs/screenshot.png`.
///
/// The synthesizer is never started; a chord is played and its blocks are rendered directly, which
/// fills the data the views show. The keys of the chord are marked as pressed.
@EnabledIfSystemProperty(named = "screenshot", matches = ".+")
class ReadmeScreenshotTest {

    /// The chord: C major over two octaves (C4, E4, G4, C5).
    private static final int[] CHORD = {60, 64, 67, 72};

    /// The view card shown: the partials that sound, colored by pitch class.
    private static final int VIEW_TAB = 0;

    @Test
    void renderReadmeScreenshot() throws Exception {
        final var file = Path.of(System.getProperty("screenshot")).toAbsolutePath();
        Files.createDirectories(file.getParent());
        // The texts come from a bundle chosen by the default locale; keep the picture in English
        final var defaultLocale = Locale.getDefault();
        Locale.setDefault(Locale.US);
        try {
            final var image = new CompletableFuture<WritableImage>();
            Platform.startup(() -> {
                try {
                    image.complete(render());
                } catch (final Throwable t) {
                    image.completeExceptionally(t);
                }
            });
            write(image.get(60, TimeUnit.SECONDS), file);
        } finally {
            Locale.setDefault(defaultLocale);
        }
    }

    private static WritableImage render() throws Exception {
        final var synthesizer = new Synthesizer();
        final var loader = new FXMLLoader(MainView.class.getResource("MainView.fxml"), Messages.getBundle());
        final var builders = new JavaFXBuilderFactory();
        loader.setBuilderFactory(type -> type == MainViewModel.class
                ? () -> new MainViewModel(synthesizer)
                : builders.getBuilder(type));
        loader.load();
        final Region root = loader.getRoot();
        final MainViewController controller = loader.getController();
        final var viewModel = (MainViewModel) loader.getNamespace().get("viewModel");

        viewModel.setInstrument(AdditiveInstrument.ORGAN);
        for (final var note : CHORD) {
            viewModel.noteOn(note);
        }
        SynthesizerRendering.render(synthesizer, 0.5);

        final var scene = new Scene(root);
        ((TabPane) root.lookup("TabPane")).getSelectionModel().select(VIEW_TAB);
        markPressed(root);
        root.applyCss();
        root.layout();
        refreshViews(root);
        final var snapshot = scene.snapshot(null);
        controller.close();
        return snapshot;
    }

    /// Marks the keys of the chord as pressed, as a mouse would.
    private static void markPressed(final Parent parent) {
        for (final var child : parent.getChildrenUnmodifiable()) {
            if (child instanceof KeyView key) {
                for (final var note : CHORD) {
                    if (key.getNote() == note) {
                        key.setActive(true);
                    }
                }
            } else if (child instanceof Parent nested) {
                markPressed(nested);
            }
        }
    }

    /// Draws the views now instead of on the next pulse of the scene.
    private static void refreshViews(final Node node) {
        if (node instanceof CanvasView view) {
            view.refresh();
        } else if (node instanceof TabPane tabs) {
            tabs.getTabs().forEach(tab -> refreshViews(tab.getContent()));
        } else if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(ReadmeScreenshotTest::refreshViews);
        }
    }

    private static void write(final WritableImage image, final Path file) throws Exception {
        final var width = (int) image.getWidth();
        final var height = (int) image.getHeight();
        final var buffered = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        final var reader = image.getPixelReader();
        for (var y = 0; y < height; y++) {
            for (var x = 0; x < width; x++) {
                buffered.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        ImageIO.write(buffered, "png", file.toFile());
    }
}
