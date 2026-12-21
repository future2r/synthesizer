package name.ulbricht.synthesizer.audio;

import java.util.List;
import java.util.stream.IntStream;

/// One of the 128 sounds of the General MIDI standard, selected on a MIDI device with a program change.
///
/// General MIDI fixes which sound a number stands for, so the name can be given without asking the
/// device: program 0 is a grand piano on every device that follows the standard. How it sounds is up to
/// the device.
///
/// @param number the program number from 0 to 127, one less than the number printed in the standard
public record MidiProgram(int number) {

    /// Number of programs General MIDI defines.
    public static final int COUNT = 128;

    /// The program selected when nothing else is set, the grand piano.
    public static final MidiProgram DEFAULT = new MidiProgram(0);

    /// Creates a program.
    ///
    /// @param number the program number from 0 to 127
    /// @throws IllegalArgumentException if the number is out of range
    public MidiProgram {
        if (number < 0 || number >= COUNT) {
            throw new IllegalArgumentException("No General MIDI program: " + number);
        }
    }

    /// {@return the key of the display name in the resource bundle}
    public String getKey() {
        return "midiProgram." + this.number;
    }

    /// {@return all programs in the order of their numbers}
    public static List<MidiProgram> getAll() {
        return IntStream.range(0, COUNT).mapToObj(MidiProgram::new).toList();
    }
}
