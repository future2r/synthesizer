# Synthesizer on Java Platform

## Introduction

This is an application exploring polyphonic sound synthesis:

* Java Platform
* JavaFX GUI Framework with FXML and the MVVM pattern

The lower part of the window shows the full keyboard of a piano, the upper part holds the settings.
Notes are played with the mouse or, on a device that supports it, with several fingers at once. The
sound is not played from files: the application renders every note itself and continuously feeds
small blocks of samples to the audio system.

**Current state:** all 88 keys can be played, up to 16 notes sound at the same time. Fourteen
instruments are available, from an organ over a piano to a church bell. Instrument, volume, balance,
concert pitch and the key labels can be set.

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
| Instrument | Selects one of fourteen instruments |
| Volume | 0 % to 100 % |
| Balance | Fully left to fully right, snaps to the center |
| Concert pitch | Frequency of A4 from 415 Hz to 443 Hz |
| Show key labels | Writes the name of the note on every key |

Instrument and concert pitch apply to the notes played from then on. Notes that are already sounding
keep the sound and the frequency they started with, just as a string that is already vibrating does
not change when the instrument is retuned.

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
* The phase of a partial is a field of its voice and continues across block boundaries. A note is one
  continuous signal, not a sequence of independent buffers - the block is only a transport window.

### Instruments

Every instrument is a sum of sines. That is not a simplification but the general case: any periodic
sound is such a sum, so a list of partials with their frequency ratios, amplitudes and decay times
covers an organ as well as a bell. Adding an instrument means adding numbers, not code.

Three properties of a partial carry the whole difference between the instruments:

* **The ratio to the fundamental.** Whole numbers make a string or a pipe. The partials of a struck
  bar or of a bell are no multiple of their fundamental, and it is exactly that which makes them sound
  like metal. The partial of a church bell at 1.2 is a minor third above its fundamental and is the
  reason a bell sounds minor although nobody played a chord.
* **The amplitude**, which decides how bright the instrument is. A clarinet is a pipe closed at one
  end and therefore carries the odd harmonics only, which is the whole of its hollow tone.
* **The decay time**, the time until the partial has fallen by 60 decibels. This is the one that turns
  a sum of sines into an instrument. A static mixture always sounds like an organ, however many
  partials it has, because the ear recognizes an instrument by the way its spectrum changes: the upper
  partials of a piano are gone within a fraction of a second while its fundamental still rings for
  seconds. In the piano that is a single expression, `5 s / n^1.5`.

A real piano string is stiff, so its partials lie slightly above the whole multiples of its
fundamental. That stretch is one formula, `n * sqrt(1 + 0.0004 * n^2)`, and without it an additive
piano sounds noticeably sterile.

Building instruments from sines has two consequences beyond the sound. A sine carries no overtone that
could exceed half the sample rate, so nothing needs band limiting - a partial whose frequency would
reach that far is simply left out when the note starts. And an inharmonic instrument is no special
case, which it would be for anything working on a whole waveform at once, because a bell has no period
to speak of.

What this cannot express is a noise component: the breath of a flute, the scratch of a bow, a cymbal,
or the thud of a piano hammer. Noise has no line spectrum and is no sum of sines.

The amplitudes of an instrument are scaled so that the loudest moment of its sound reaches full scale.
Scaling by the sum of the amplitudes instead would need no measurement, but the partials never reach
their maximum at the same moment, so a rich instrument would end up at a quarter of full scale and
selecting another instrument would change the volume rather than the sound.

`SineTable` holds one period of a sine so that it can be looked up instead of computed. This is the
innermost operation of the whole synthesizer - once per partial, voice and frame - and a lookup with
linear interpolation costs about a seventh of `Math.sin`. One table serves every partial of every
voice; unlike a table holding a whole waveform it needs no variant per octave.

### Voices

Up to 16 notes sound at the same time. A note is played on the voice that already carries it, else on
a free one, else on the quietest one. Taking a voice away from a sounding note is audible as a click,
because the new note starts its partials at the beginning of their period while the old one was
somewhere in the middle; choosing the quietest voice keeps that step as small as it can be.

The amplitude of a note is not switched on and off but ramped, with times that belong to the
instrument: 2 ms for a marimba, 80 ms for a bowed string. Starting a note at full amplitude would
place a step into the signal, and a step is heard as a click no matter how short the note is. The same
reasoning applies at the other end: closing the application fades the output out before the render
thread is stopped, and the line is drained before it is closed.

There is no sustain level and no decay stage in the envelope of a note, although a synthesizer
envelope usually has both. The fading sits in the decay times of the partials instead, and it belongs
there: a piano does not fade as a whole. A voice therefore gives itself back once all of its partials
have fallen below what a 16 bit sample can represent, whether the key is still held or not.

A single note can never leave the range a sample can hold, but a chord sums up to 16 voices and can.
The mixed signal is therefore limited before it is scaled to 16 bit.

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
    * `Voice` - Produces the sound of one note as the sum of its partials
    * `NoteQueue` - Lock-free ring buffer handing the note events to the render thread
    * `Instrument` - What an instrument is made of, `AdditiveInstrument` holds all of them
    * `Partial` - One sine of an instrument: ratio, amplitude and decay time
    * `Envelope` - The rise and fall of the amplitude of a whole note
    * `SineTable` - One period of a sine, looked up instead of computed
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
