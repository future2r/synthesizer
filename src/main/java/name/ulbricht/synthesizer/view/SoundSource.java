package name.ulbricht.synthesizer.view;

import name.ulbricht.synthesizer.audio.MidiOutput;

/// What produces the sound of the keys: the additive synthesizer of this application or a MIDI device.
public sealed interface SoundSource {

    /// The additive synthesizer of this application.
    SoundSource ADDITIVE = new Additive();

    /// {@return the key the source is stored under in the preferences}
    String getKey();

    /// The additive synthesizer of this application, which renders every note itself.
    record Additive() implements SoundSource {

        @Override
        public String getKey() {
            return "additive";
        }
    }

    /// A MIDI device, which produces the sound and plays it on its own audio output.
    ///
    /// @param output the output sending the notes to the device
    record Midi(MidiOutput output) implements SoundSource {

        @Override
        public String getKey() {
            // The name is all that stays the same from one start to the next
            return "midi:" + this.output.getName();
        }
    }
}
