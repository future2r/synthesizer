# Synthesizer on Java Platform

## Introduction

This is an application exploring polyphonic sound synthesis:

* Java Platform
* JavaFX GUI Framework with FXML and the MVVM pattern

The lower part of the window shows the full keyboard of a piano, the upper part holds the settings.
Notes are played with the mouse or, on a device that supports it, with several fingers at once. The
sound is not played from files: the application renders every note itself and continuously feeds
small blocks of samples to the audio system.

**Current state:** all 88 keys can be played, up to 16 notes sound at the same time. The only
instrument is a pure sine. Instrument, volume, balance, concert pitch and the key labels can be set.

## Prerequisites

Install VS Code:

    winget install --id Microsoft.VisualStudioCode

Install VS Code extensions:

    code --install-extension vscjava.vscode-java-pack
    code --install-extension redhat.vscode-xml

Install Java Development Kit (JDK):

    winget install --id Microsoft.OpenJDK.25

## Workspace

Open the workspace in VS Code:

    File > Open Workspace from File... > Synthesizer.code-workspace

This workspace contains editor settings, Maven configuration and extension recommendations.

Configure JDK in your user settings:

    "java.jdt.ls.java.home": "C:/Program Files/Microsoft/jdk-25.0.4.7-hotspot",
    "java.home": "C:/Program Files/Microsoft/jdk-25.0.4.7-hotspot",
    "java.configuration.runtimes": [
        {
            "name": "JavaSE-25",
            "path": "C:/Program Files/Microsoft/jdk-25.0.4.7-hotspot"
        }
    ]

One debug launch configuration is available (F5):

* **Synthesizer** - Starts the application

## Build and Run

Build the project:

    ./mvnw clean package

Run the application from VS Code using the launch configuration (F5).

Alternatively, run it from the command line (requires `JAVA_HOME` to be set and a prior build):

    Synthesizer.cmd

or directly:

    java --enable-native-access=javafx.graphics --module-path target/lib --module name.ulbricht.synthesizer

## Usage

| Input | Effect |
| --- | --- |
| Click a key | Plays its note until the button is released |
| Drag across the keyboard | Glissando, the note follows the key under the pointer |
| Touch with several fingers | Plays a chord, every finger holds its own note |
| Instrument | Selects the waveform, currently a sine only |
| Volume | 0 % to 100 % |
| Balance | Fully left to fully right, snaps to the center |
| Concert pitch | Frequency of A4 from 415 Hz to 443 Hz |
| Show key labels | Writes the name of the note on every key |

The concert pitch applies to the notes played from then on. Notes that are already sounding keep the
frequency they started with, just as a string that is already vibrating does not change when the
instrument is retuned.

The key labels disappear on their own once the window gets too narrow for them to be readable. The
black keys are much narrower than the white ones, so their labels need a considerably wider window.

The application is localized in English and German. The language follows the system, and it can be
overridden for one run:

    java -Duser.language=en --module-path target/lib --module name.ulbricht.synthesizer

Note names are part of the translation and are not merely spelled differently: the two semitones
English calls **A#** and **B** are called **B** and **H** in German.

## The Keyboard

The keyboard covers the 88 keys of a piano, from A0 to C8, which are the MIDI note numbers 21 to 108.
52 of them are white and 36 are black.

The white keys share the available width evenly, the black ones are drawn on top of them and sit on
the border between the two white keys they belong between. Two details make this work:

* The borders between the white keys are rounded to whole pixels first, and the width of a key is
  derived from the two borders around it. Rounding a position and a width on their own would leave a
  gap of one pixel between some of the keys.
* The black keys are added to the scene graph after the white ones and therefore lie above them. A
  position in the overlapping area belongs to the black key, which the search for the key under the
  pointer gets right by going through the keys from the last one to the first.

Pointer and fingers are tracked on the keyboard as a whole rather than on the individual keys,
because a drag would otherwise stay with the key it started on and could never reach the next one.
Every finger is followed by the identifier of its touch point, so several fingers hold several notes.
The touch events are consumed, because a device that reports touches also derives mouse events from
them, and an unconsumed touch would play its note twice.

## How the Sound is Generated

The audio output is `javax.sound.sampled.SourceDataLine`, which is part of `java.desktop`. The
format is 48000 Hz, 16 bit signed, two channels, little endian.

`Synthesizer` renders the signal in small blocks of 256 frames, about 5.3 ms each, and hands every
block to the line. The line buffers four blocks, so the output latency stays around 21 ms.

A few properties of the implementation are load-bearing:

* A dedicated daemon thread renders the blocks and blocks in `SourceDataLine.write(...)`. The audio
  hardware therefore sets the pace - the application does not need a timer.
* The render loop allocates no memory, acquires no locks and performs no I/O other than the write.
  A stall in this loop would be immediately audible as a dropout. The voices are allocated up front
  and reused, so playing a note does not create an object.
* Notes travel from the JavaFX application thread to the render thread through `NoteQueue`, a ring
  buffer with a single writer and a single reader. It carries no lock, only two counters: the writer
  fills a slot and publishes it with one volatile write, the reader takes a slot and reports it
  consumed with one volatile write. An array holding the state of every key would have been simpler,
  but a key pressed and released between two blocks would leave no trace in it.
* Volume and balance are interpolated per sample, not per block. Applying a new value once per block
  would produce a step every 256 samples, audible as a rasping artifact. A one-pole filter with a
  time constant of 20 ms smooths the change instead.
* The phase of a voice is a field and continues across block boundaries. A note is one continuous
  signal, not a sequence of independent buffers - the block is only a transport window.

### Voices

Up to 16 notes sound at the same time. A note is played on the voice that already carries it, else on
a free one, else on the voice that has been sounding longest.

The amplitude of a voice is not switched on and off but ramped: 5 ms to rise and 60 ms to fall.
Starting a note at full amplitude would place a step into the signal, and a step is heard as a click
no matter how short the note is. The same reasoning applies at the other end: closing the application
fades the output out before the render thread is stopped, and the line is drained before it is
closed.

A single tone can never leave the range a sample can hold, but a chord sums up to 16 voices and can.
The mixed signal is therefore limited before it is scaled to 16 bit.

### Instruments

`Instrument` has one method that returns the value of the wave for a phase of the fundamental. That
one method is enough for what is planned:

* A plain waveform - the `Waveform` enumeration, currently a sine, later a sawtooth, a square or a
  triangle. Everything but the sine carries overtones far above the fundamental, which alias audibly
  in the upper octaves and therefore need to be band limited before they are worth offering.
* An instrument built from several superimposed waves. Its partials are integer multiples of the
  fundamental and can be derived from the same phase, so it needs no change to the interface.

The frequency itself is not part of the instrument. `Voice` turns it into a phase increment once when
the note starts, so the instrument never sees it.

## Project Structure

The project is organized as a single-module Maven project:

* `pom.xml` - Build configuration, targets Java 25, depends on JavaFX and JUnit
* `src/main/java/module-info.java` - Java module `name.ulbricht.synthesizer`
* `src/main/java/name/ulbricht/synthesizer/` - Application code
    * `SynthesizerApplication` - Entry point, shows the primary stage and releases the audio output
      when the application stops
    * `Messages` - Access to the localized texts where FXML cannot resolve them itself
* `src/main/java/name/ulbricht/synthesizer/audio/` - Audio synthesis, output and musical pitches
    * `Synthesizer` - Owns the output line, the render thread and the voices
    * `Voice` - Produces the sound of one note including its amplitude ramps
    * `NoteQueue` - Lock-free ring buffer handing the note events to the render thread
    * `Instrument` - The wave an instrument produces, `Waveform` implements the plain waveforms
    * `Pitch` - MIDI note numbers, frequencies and localized note names
    * `ConcertPitch` - The pitch the keyboard is tuned to, given as the frequency of A4
* `src/main/java/name/ulbricht/synthesizer/view/` - JavaFX views following the MVVM pattern
    * `MainView` - Loads the view from FXML and hands the loader back
    * `MainViewController` - Binds the controls to the view model
    * `MainViewModel` - Owns the `Synthesizer`, holds the settings as properties and turns the keys
      into notes of the right frequency
    * `KeyboardView` - The 88 keys, their layout and the handling of mouse and touch
    * `KeyView` - One key
* `src/main/resources/name/ulbricht/synthesizer/` - View definition, style sheet and translations

The build produces the application JAR in `target/lib` and copies the runtime dependencies next to
it, so the application can be started from the module path.
