import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

/// Generates the application icon of Synthesizer: three piano keys with a waveform above them on a dark
/// rounded square.
///
/// Run it from the project root with `java tools/IconGenerator.java`. It overwrites the window icons
/// `app-<size>.png` in the resources and the icons jpackage uses for Windows (ICO), Linux (PNG) and
/// macOS (ICNS). Every size is drawn on its own with Java2D, so small sizes can be simplified.
public final class IconGenerator {

    /// The directory of the window icons, loaded by the application at runtime.
    private static final Path WINDOW_ICON_DIRECTORY = Path.of("src/main/resources/name/ulbricht/synthesizer/icons");

    /// The Windows icon for jpackage.
    private static final Path ICO_FILE = Path.of("src/packaging/windows/synthesizer.ico");

    /// The Linux icon for jpackage.
    private static final Path LINUX_PNG_FILE = Path.of("src/packaging/linux/synthesizer.png");

    /// The macOS icon for jpackage.
    private static final Path ICNS_FILE = Path.of("src/packaging/macos/synthesizer.icns");

    /// The sizes of the window icons.
    private static final int[] WINDOW_ICON_SIZES = {16, 20, 24, 32, 40, 48, 64, 128, 256};

    /// The sizes in the Windows icon.
    private static final int[] ICO_SIZES = {16, 20, 24, 32, 40, 48, 64, 256};

    /// The size of the Linux icon.
    private static final int LINUX_PNG_SIZE = 256;

    /// The sizes in the macOS icon, each with the type of its entry in `ICNS_TYPES`.
    private static final int[] ICNS_SIZES = {16, 32, 64, 128, 256, 512, 1024};

    /// The entry types of the macOS icon, all of them holding PNG data.
    private static final String[] ICNS_TYPES = {"icp4", "icp5", "icp6", "ic07", "ic08", "ic09", "ic10"};

    private IconGenerator() {
    }

    /// Writes all icon files.
    ///
    /// @param args not used
    /// @throws IOException if a file cannot be written
    public static void main(final String[] args) throws IOException {
        for (final var size : WINDOW_ICON_SIZES) {
            writePng(WINDOW_ICON_DIRECTORY.resolve("app-" + size + ".png"), size);
        }
        writeIco(ICO_FILE, ICO_SIZES);
        writePng(LINUX_PNG_FILE, LINUX_PNG_SIZE);
        writeIcns(ICNS_FILE, ICNS_SIZES, ICNS_TYPES);
    }

    /// Draws the motif: three white piano keys with a black key between the first two and a waveform above
    /// them, on a dark rounded square. Above 24 pixels the waveform adds a third harmonic to the sine, as in
    /// an additive synthesizer; up to 24 pixels it is a plain sine and all lines are thicker. The keys are
    /// aligned to whole pixels, so the gaps between them stay sharp.
    ///
    /// @param g the graphics to draw on, with antialiasing on and a transparent background
    /// @param size the width and height of the icon in pixels
    private static void draw(final Graphics2D g, final int size) {
        final var small = size <= 24;
        final var background = new Color(0x2B3A55);
        final var backgroundDark = new Color(0x18213A);
        final var foreground = new Color(0xF4F6FA);
        final var accent = new Color(0xFFB74D);

        // Background: the rounded square shared with the sibling project sound
        final var inset = size * 0.03;
        final var extent = size - 2 * inset;
        g.setPaint(new GradientPaint(0, (float) inset, background, 0, (float) (size - inset), backgroundDark));
        g.fill(new RoundRectangle2D.Double(inset, inset, extent, extent, size * 0.44, size * 0.44));

        // White keys with rounded lower corners
        final var gap = Math.max(1, Math.round(size * 0.035f));
        final var keyWidth = Math.round((size * 0.66f - 2 * gap) / 3);
        final var keysWidth = 3 * keyWidth + 2 * gap;
        final var keysLeft = Math.round((size - keysWidth) / 2.0f);
        final var keysTop = Math.round(size * (small ? 0.46f : 0.50f));
        final var keyHeight = Math.round(size * (small ? 0.86f : 0.84f)) - keysTop;
        final var corner = small ? 0.0 : keyWidth * 0.3;
        g.setColor(foreground);
        for (var key = 0; key < 3; key++) {
            final var x = keysLeft + key * (keyWidth + gap);
            g.fill(new Rectangle2D.Double(x, keysTop, keyWidth, keyHeight / 2.0));
            g.fill(new RoundRectangle2D.Double(x, keysTop, keyWidth, keyHeight, corner, corner));
        }

        // Black key between the first two white keys, in the dark colour of the background
        final var blackWidth = small ? gap + 2 : Math.round(keyWidth * 0.6f);
        final var blackLeft = keysLeft + keyWidth + (gap - blackWidth) / 2.0;
        final var blackHeight = Math.round(keyHeight * 0.6f);
        g.setColor(backgroundDark);
        g.fill(new Rectangle2D.Double(blackLeft, keysTop, blackWidth, blackHeight / 2.0));
        g.fill(new RoundRectangle2D.Double(blackLeft, keysTop, blackWidth, blackHeight, corner, corner));

        // Waveform above the keys
        final var waveLeft = keysLeft + size * 0.03;
        final var waveRight = keysLeft + keysWidth - size * 0.03;
        final var center = size * (small ? 0.25 : 0.28);
        final var amplitude = size * (small ? 0.11 : 0.12);
        final var periods = small ? 1.0 : 1.5;
        // The largest third harmonic that still leaves the crests without a dip, which flattens them
        final var third = small ? 0.0 : 1.0 / 9;
        final var steps = 96;
        final var wave = new Path2D.Double();
        for (var step = 0; step <= steps; step++) {
            final var phase = 2 * Math.PI * periods * step / steps;
            final var value = (Math.sin(phase) + third * Math.sin(3 * phase)) / (1 - third);
            final var x = waveLeft + (waveRight - waveLeft) * step / steps;
            final var y = center - amplitude * value;
            if (step == 0) {
                wave.moveTo(x, y);
            } else {
                wave.lineTo(x, y);
            }
        }
        final var stroke = Math.max(1.5, size * (small ? 0.10 : 0.07));
        g.setColor(accent);
        g.setStroke(new BasicStroke((float) stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(wave);
    }

    /// Draws the icon in one size.
    ///
    /// @param size the width and height in pixels
    /// @return the icon with a transparent background
    private static BufferedImage render(final int size) {
        final var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        final var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            draw(g, size);
        } finally {
            g.dispose();
        }
        return image;
    }

    /// Draws the icon in one size and encodes it as PNG.
    ///
    /// @param size the width and height in pixels
    /// @return the PNG data
    /// @throws IOException if the image cannot be encoded
    private static byte[] encodePng(final int size) throws IOException {
        final var bytes = new ByteArrayOutputStream();
        ImageIO.write(render(size), "png", bytes);
        return bytes.toByteArray();
    }

    /// Writes the icon in one size as a PNG file.
    ///
    /// @param file the file to write
    /// @param size the width and height in pixels
    /// @throws IOException if the file cannot be written
    private static void writePng(final Path file, final int size) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, encodePng(size));
    }

    /// Writes a Windows icon whose entries are PNG images.
    ///
    /// @param file the file to write
    /// @param sizes the sizes of the entries in pixels, at most 256
    /// @throws IOException if the file cannot be written
    private static void writeIco(final Path file, final int[] sizes) throws IOException {
        final var pngs = new byte[sizes.length][];
        var length = 6 + 16 * sizes.length;
        for (var index = 0; index < sizes.length; index++) {
            pngs[index] = encodePng(sizes[index]);
            length += pngs[index].length;
        }
        final var buffer = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
        buffer.putShort((short) 0).putShort((short) 1).putShort((short) sizes.length);
        var offset = 6 + 16 * sizes.length;
        for (var index = 0; index < sizes.length; index++) {
            // A width or height of 256 is stored as 0
            final var dimension = (byte) (sizes[index] & 0xFF);
            buffer.put(dimension).put(dimension).put((byte) 0).put((byte) 0);
            buffer.putShort((short) 1).putShort((short) 32);
            buffer.putInt(pngs[index].length).putInt(offset);
            offset += pngs[index].length;
        }
        for (final var png : pngs) {
            buffer.put(png);
        }
        Files.createDirectories(file.getParent());
        Files.write(file, buffer.array());
    }

    /// Writes a macOS icon whose entries are PNG images.
    ///
    /// @param file the file to write
    /// @param sizes the sizes of the entries in pixels
    /// @param types the four-character type of each entry
    /// @throws IOException if the file cannot be written
    private static void writeIcns(final Path file, final int[] sizes, final String[] types) throws IOException {
        final var entries = new ByteArrayOutputStream();
        for (var index = 0; index < sizes.length; index++) {
            final var png = encodePng(sizes[index]);
            entries.write(types[index].getBytes(StandardCharsets.US_ASCII));
            entries.write(ByteBuffer.allocate(4).putInt(8 + png.length).array());
            entries.write(png);
        }
        final var icns = new ByteArrayOutputStream();
        icns.write("icns".getBytes(StandardCharsets.US_ASCII));
        icns.write(ByteBuffer.allocate(4).putInt(8 + entries.size()).array());
        entries.writeTo(icns);
        Files.createDirectories(file.getParent());
        Files.write(file, icns.toByteArray());
    }
}
