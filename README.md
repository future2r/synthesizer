# Synthesizer

Polyphonic additive synthesizer with Java 27 and JavaFX 27, built with FXML and the MVVM pattern.

![Synthesizer: a C major chord on the organ, three screens with its partials, waveform and instrument sheet above the display, the wheels and the knobs, and the keyboard with the four pressed keys](docs/screenshot.png)

The window looks like the front panel of a synthesizer: three screens on which the sound can be watched,
below them a display with two endless wheels, knobs and a switch for the settings, and at the bottom the full keyboard of a piano.
Notes are played with the mouse or, on a device that supports it, with several fingers at once. The sound is not played from files: the application renders every
note itself and continuously feeds small blocks of samples to the audio system.

**Current state:** all 88 keys can be played, up to 16 notes sound at the same time. Fourteen
instruments are available, from an organ over a piano to a church bell. Instrument, volume, balance,
concert pitch and the key names can be set. Three views show the partials that sound, the waveform
that leaves the synthesizer, and what the selected instrument is made of. Instead of its own sound, the
keyboard can play a MIDI device, such as the synthesizer of the operating system or the one built into
Java, with the 128 sounds of General MIDI.

## Requirements

- JDK 27, with `JAVA_HOME` pointing to it: Maven runs on it.
- An entry for this JDK in `~/.m2/toolchains.xml`: compiling, testing, running and packaging use it.

  ```xml
  <toolchains>
      <toolchain>
          <type>jdk</type>
          <provides>
              <version>27</version>
          </provides>
          <configuration>
              <jdkHome>/path/to/jdk-27</jdkHome>
          </configuration>
      </toolchain>
  </toolchains>
  ```

Maven itself is provided by the Maven Wrapper.

The application needs an audio output; without one it shows a message and exits. Building and testing do not.

## Build and run

| Command | Result |
|---|---|
| `./mvnw verify` | Compiles (warnings are errors), checks the code style with Checkstyle, runs the tests, checks the Javadoc for completeness |
| `./mvnw compile exec:exec` | Starts the synthesizer |
| `./mvnw -Ppackage package` | Runtime image (`target/image`), application folder (`target/dist/Synthesizer`) and its ZIP |

On Windows use `mvnw.cmd` instead of `./mvnw`.

The picture at the top of this file is rendered without a window and without playing a sound:
`./mvnw test -Dtest=ReadmeScreenshotTest -Dscreenshot=docs/screenshot.png`.

## Usage

| Input | Effect |
| --- | --- |
| Click a key | Plays its note until the button is released |
| Drag across the keyboard | Glissando, the note follows the key under the pointer |
| Touch with several fingers | Plays a chord, every finger holds its own note; a key held by several fingers sounds until the last one leaves it |
| Sound source wheel | Turns through the additive synthesis of this application and the MIDI devices of the system; the source is switched once the wheel has rested for a moment |
| Instrument wheel | Turns through the fourteen instruments, or through the 128 General MIDI programs of a MIDI device; turned quickly, it skips some of the programs |
| Turn a wheel | Circle around its center with the mouse or a finger; the mouse wheel and the arrow keys turn it by single steps, the page keys turn the instrument wheel by 8, the size of a General MIDI group |
| Volume | Knob from 0 % to 100 % |
| Balance | Knob from fully left to fully right, snaps to the center |
| Concert pitch | Rotary switch for the frequency of A4 from 415 Hz to 443 Hz |
| Drag a knob up or to the right | Turns it clockwise, down or to the left turns it back; the mouse wheel and the arrow keys turn it in steps |
| Key names | Push button, writes the name of the note on every key; its light shows whether it is on |
| Full screen | Push button, fills the screen with the instrument; F11 does the same, and Escape ends it as well |

Instrument and concert pitch apply to the notes played from then on. Notes that are already sounding
keep the sound and the frequency they started with, just as a string that is already vibrating does
not change when the instrument is retuned.

The settings are stored in the user preferences (`java.util.prefs`, node `name/ulbricht/synthesizer`) when
the application is closed, and restored at the next start. The full screen is not one of them: the application always starts in a window.

Knobs and buttons can be used with one finger while others hold keys.

The black keys are much narrower than the white ones. Their labels are written in two lines, the octave below the
note, and in a smaller font if the window is narrow, so that they stay visible down to the smallest window.

The application is localized in English and German. The language follows the system, and it can be
overridden for one run:

    ./mvnw compile exec:exec "-Djvm.options=--enable-native-access=javafx.graphics -Duser.language=en"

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
A device that reports touches also derives mouse events from them. The keyboard ignores the derived ones,
because a touch would play its note twice otherwise. A key several fingers rest on plays its note
once and keeps it until the last of them has left.

## Watching the Sound

Each of the three screens above the settings shows one view of the sound. Partials and waveform are redrawn with
every frame, the instrument sheet only when another instrument is selected. While a MIDI device plays, the
screens show [what is played and sent](#playing-a-midi-device) instead.

All three screens share a grid of ten columns and eight rows. The labels stand in the margins around it, so
no line crosses them. Partials and waveform **glow after** like the phosphor of a tube: instead of being
cleared, the picture is darkened a little before the next one is drawn, by an amount that follows from the
time passed and not from the number of pictures.

**Partials** shows every partial that currently sounds as a line at its own frequency, over the
ten octaves up to 16 kHz. The picture is not computed from the output but read from the synthesizer, which knows the
frequency and the level of every partial exactly. A transform of the output could not show the same thing: at 48 kHz a 2048 point
transform has bins 23.4 Hz apart, while the partials of the lowest key are 27.5 Hz apart, so they
cannot be told apart. Bins fine enough for that need a window of 170 ms, and the sixteenth partial of
a piano has a decay time of 78 ms - it is gone before the window is full. The time-frequency trade-off
lands exactly on the parameter the instruments are built around.

The other side of that coin: a picture drawn from the model cannot show aliasing, because the model has
no partial above half the sample rate. Only a transform of the output could, and that is what it would
be needed for if the instruments ever stopped being sums of sines.

Both scales are logarithmic. Frequency, because every octave should take the same space, a column of the grid - linear would
push the lowest five octaves into the leftmost tenth of the width. Level, because a partial at an
amplitude of 0.05 would otherwise be a pixel above the axis. A row of the grid is 6 dB, the half of an
amplitude, and the scale ends at -48 dB. The second one has a side effect that
turns out to be the real gain: an exponential decay becomes an even slide, so a decay time can be read
straight off the picture. The hue of a partial follows the pitch class of its note, so all octaves of one note share
a color and the partials of a chord stay apart.

**Waveform** shows the samples that were written to the audio output, taken after the limiter, so the
amplitude ramps, the panning and a clipped chord are all visible. The picture is **triggered** on the
steepest rising zero crossing of the sum of both channels, refined between the two samples enclosing it, and each pixel
column shows the minimum and the maximum of the signal across it, sampled at fractional positions that
keep their distance to the trigger. Without the trigger the curve would jump across the area with every
frame, because the frame rate is not synchronized with the sound.

The time shown follows the lowest partial that sounds: a column of the grid covers the smallest step of the
series 1, 2, 5, 10 with which the picture holds at least two and a half periods. That is 10 ms for the lowest key
and 1 ms for the middle C, so a low note shows whole periods and a high one more than a dense band. The value is
shown below the grid.

**Instrument** needs no audio at all - everything in it follows from the partials of the selected
instrument. The upper half is one bar per partial over its ratio to the fundamental, with the
ratio below it: 2 is an octave above the note played. The partials of an organ are whole multiples, the ones of a
bell are not. A piano string is stiff and its partials lie slightly higher, but they are numbered as multiples. The
lower half is the course of a note, the sum of its partials from the key going down until the sound has died away.
A dashed line marks the moment the key is released. An organ stays level until then, while a piano has lost most of its
sound long before. That is the whole difference between the two in one picture, which makes this the view to tune
the numbers in.

### Getting the Data out of the Render Loop

Two mechanisms, because there are two kinds of data, and neither may block the audio thread.

`WaveformBuffer` carries a stream of samples. The writer appends without any memory barrier and makes
the whole block visible with a single volatile write at the end, so the cost in the render loop is one
store per block instead of one per sample. Its 16384 frames per channel are enough even for the
lowest sound: at the lowest concert pitch A0 sits at 25.9 Hz and the lowest partial of the bell an octave below, so a
full period of look-back is 3702 frames, plus a window of up to 200 ms or 9600 frames.

`SpectrumSnapshot` carries a picture of a state rather than a stream, and that changes what it takes. A
single buffer would tear, because the writer overwrites the same places every block and the display
would read the frequency of one partial together with the level of another. Three buffers in turn solve
it: the writer fills one, publishes it with a single volatile write and moves on, so the buffer just
published is not touched for two more blocks. Reading the fields of the voices directly from the user
interface thread would be a data race instead, because access to a `double` is not guaranteed atomic
without `volatile`.

An `AnimationTimer` drives the redraw. It runs on the user interface thread in step with the frames the
scene is drawn in, so no timer of its own is needed. The other direction, having the audio thread push
its data with `Platform.runLater`, would mean allocating in the render loop and could stall it.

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
  but a key pressed and released between two blocks would leave no trace in it. The release of such a
  note waits for the next block, so that it is heard.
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

The amplitudes of an instrument are scaled so that the loudest moment of its sound would reach full scale
if no partial faded. Instruments whose upper partials fade fast stay below it, most of all on low notes: a
harpsichord reaches about 80 percent on A4 and a third on A1.
Scaling by the sum of the amplitudes instead would need no measurement, but the partials never reach
their maximum at the same moment, so a rich instrument would end up at about half of full scale and
selecting another instrument would change the volume rather than the sound.

`SineTable` holds one period of a sine so that it can be looked up instead of computed. This is the
innermost operation of the whole synthesizer - once per partial, voice and frame - and a lookup with
linear interpolation costs about a seventh of `Math.sin`. One table serves every partial of every
voice; unlike a table holding a whole waveform it needs no variant per octave.

### Voices

Up to 16 notes sound at the same time. A note is played on a free voice, else on the
one that already carries it, else on the quietest one. A note that is repeated while it still sounds fades
out on its old voice. Taking a voice away from a sounding note can be audible as a click, because it cuts
off what the voice was playing; choosing the quietest voice keeps that step as small as it can be. A note
that is still rising counts as loud as it is about to become, so a new note does not silence the one
struck just before it.

The amplitude of a note is not switched on and off but ramped, with times that belong to the
instrument: 2 ms for a marimba, 80 ms for a bowed string. Starting a note at full amplitude would
place a step into the signal, and a step is heard as a click no matter how short the note is. The same
reasoning applies at the other end: closing the application fades the output out before the render
thread is stopped, and the line is drained before it is closed.

There is no sustain level and no decay stage in the envelope of a note, although a synthesizer
envelope usually has both. The fading sits in the decay times of the partials instead, and it belongs
there: a piano does not fade as a whole. A voice therefore gives itself back once all of its partials
have fallen below what a 16 bit sample can represent, whether the key is still held or not.

A single note can already reach full scale, so a chord, which sums up to 16 voices, can leave the range a
sample can hold. The mixed signal is therefore limited before it is scaled to 16 bit.

## Playing a MIDI Device

The sound source can be switched from the additive synthesis to a MIDI device. Every device of
`javax.sound.midi` that accepts messages is offered, except the sequencers. On Windows these are the
**Microsoft GS Wavetable Synth**, the **Microsoft MIDI Mapper** in front of it, and **Gervill**, the
software synthesizer built into the JDK, which loads the sound set of Windows (`gm.dls`) when there is
one. An instrument connected to a MIDI output appears as well.

`MidiOutput` sends every note on the first channel with a fixed velocity, because the keyboard on the
screen cannot tell how hard a key is hit. The settings travel as MIDI messages:

| Setting | Message |
| --- | --- |
| Instrument | Program change, one of the 128 General MIDI programs |
| Volume | Channel volume (controller 7), the square root of the volume, because the device takes the square of the value as its gain |
| Balance | Pan (controller 10) |
| Concert pitch | Pitch bend, with the range set to two semitones through registered parameter 0 when the device is opened |

A MIDI device offers no standard way to retune A4, so the concert pitch bends the pitch instead. Unlike
the additive synthesis, the bend reaches the notes that already sound as well.

The device plays on its own audio output, so its sound never passes through the application. The
screens therefore show what the application does know, under the names printed in a second color:

* **Note history** in place of the partials: the keys of the last five seconds, moving to the left. A bar is as
  long as its key was held, not as long as its note sounded.
* **Notes** in place of the waveform: the notes held on a grand staff, with the name of the chord they make up.
  Triads and seventh chords are recognized in every inversion; a slash precedes the lowest note if it is not the
  root. Very low and very high notes are written one or two octaves closer to the middle, marked with 8vb, 15mb, 8va or 15ma.
* **Instrument** keeps its name: the eight programs of the General MIDI group around the selected one, and the
  values sent for volume, balance and concert pitch.

The delay between a key and its sound is the device's own: Gervill buffers about 120 ms when it
opens its line itself, and the Windows synthesizer is known for a similar delay. Gervill could render
into the line of this application instead, with the delay of the additive synthesis, but only through
`com.sun.media.sound.AudioSynthesizer`, which `java.desktop` does not export.

The device is opened when it is selected and closed when another source takes over. The notes of the
keys held at that moment are released on the old source, because no release would reach it otherwise.
A device that cannot be opened, because another program uses it for instance, is reported, and the
keyboard returns to the additive synthesis. The additive synthesizer keeps its audio output open the
whole time, so switching back needs nothing to be opened again.

## Releases

A release is a commit whose POM carries the version without `-SNAPSHOT`, with a tag `vX.Y.Z` on it
(numbers only, as jpackage requires). The next commit moves on to the next `-SNAPSHOT` version. The
example releases `1.0.0` from an up-to-date `main` without local changes; the quotes are needed in
PowerShell.

1. Set the release version. The property `app.version` in `pom.xml` never has the suffix `-SNAPSHOT`
   and must already be the same version; if not, set it as in step 4.

   ```
   ./mvnw versions:set "-DnewVersion=1.0.0" "-DgenerateBackupPoms=false"
   ```

2. Check the build.

   ```
   ./mvnw verify
   ```

3. Commit and tag.

   ```
   git commit -am "Release 1.0.0"
   git tag v1.0.0
   ```

4. Set the next development version, check the build again and commit it.

   ```
   ./mvnw versions:set "-DnewVersion=1.0.1-SNAPSHOT" "-DgenerateBackupPoms=false"
   ./mvnw versions:set-property "-Dproperty=app.version" "-DnewVersion=1.0.1" "-DgenerateBackupPoms=false"
   ./mvnw verify
   git commit -am "Start development of 1.0.1"
   ```

5. Push the branch and the tag.

   ```
   git push origin main v1.0.0
   ```

The tag starts the workflow `.github/workflows/release.yml`. It stops if the tag, the version of the
project and `app.version` differ. Otherwise it builds and tests the application with `-Ppackage` on
Windows (x64) and Linux (x64), and publishes a GitHub release with the two ZIPs
`synthesizer-X.Y.Z-win.zip` and `synthesizer-X.Y.Z-linux.zip`. The ZIPs contain the application folder
with its own Java runtime; nothing needs to be installed. They are not signed.

Afterwards, complete the release notes on GitHub: the generated ones list only pull requests. If the
workflow fails because of the code or the configuration, fix it and release the next version instead of
moving the tag.

## Icons

The application icon shows three piano keys with a waveform above them. It is drawn with Java2D by
`tools/IconGenerator.java`, a single-file program outside the Maven sources. Run it from the project
root with JDK 27 to regenerate all icon files:

```
java tools/IconGenerator.java
```

It overwrites:

* `src/main/resources/name/ulbricht/synthesizer/icons/app-<size>.png` - the window icons in 16, 20, 24, 32,
  40, 48, 64, 128 and 256 pixels, set on the primary stage by `AppIcons`
* `src/packaging/windows/synthesizer.ico`, `src/packaging/linux/synthesizer.png` and
  `src/packaging/macos/synthesizer.icns` - the icons `jpackage` gives the packaged application

The generated files are committed; never edit them by hand.

## Project Structure

The project is organized as a single-module Maven project:

* `pom.xml` - Build configuration, targets Java 27, depends on JavaFX and JUnit
* `src/main/java/module-info.java` - Java module `name.ulbricht.synthesizer`
* `src/main/java/name/ulbricht/synthesizer/` - Application code
    * `Main` - Entry point, only launches the JavaFX application
    * `SynthesizerApp` - JavaFX application class, shows the primary stage and releases the audio
      output when the application stops
    * `AppIcons` - Loads the application icon in all sizes and sets it on a stage
    * `Messages` - Access to the localized texts where FXML cannot resolve them itself
* `src/main/java/name/ulbricht/synthesizer/audio/` - Audio synthesis, output and musical pitches
    * `Synthesizer` - Owns the output line, the render thread and the voices
    * `Voice` - Produces the sound of one note as the sum of its partials
    * `NoteQueue` - Lock-free ring buffer handing the note events to the render thread
    * `WaveformBuffer` - Lock-free ring buffer handing the rendered samples to the display
    * `SpectrumSnapshot` - Three buffers in turn handing the sounding partials to the display
    * `Instrument` - What an instrument is made of, `AdditiveInstrument` holds all of them
    * `Partial` - One sine of an instrument: ratio, amplitude and decay time
    * `Envelope` - The rise and fall of the amplitude of a whole note
    * `SineTable` - One period of a sine, looked up instead of computed
    * `Pitch` - MIDI note numbers, frequencies and localized note names
    * `ConcertPitch` - The pitch the keyboard is tuned to, given as the frequency of A4
    * `MidiOutput` - Plays the notes on a MIDI device and sends it the settings
    * `MidiProgram` - One of the 128 sounds of General MIDI
    * `Chord` - Finds the chord some notes make up
* `src/main/java/name/ulbricht/synthesizer/view/` - JavaFX views following the MVVM pattern
    * `MainView` - Loads the view from FXML and hands the loader back
    * `MainViewController` - Binds the controls to the view model
    * `MainViewModel` - Owns the `Synthesizer` and the `MidiOutput`s, holds the settings as properties,
      stores them, and turns the keys into notes of the right frequency on the selected sound source
    * `SoundSource` - What plays the keys: the additive synthesis or a MIDI device
    * `KeyboardView` - The 88 keys, their layout and the handling of mouse and touch
    * `KeyView` - One key
    * `Knob` - A slider in the shape of a knob, turned with mouse, wheel, touch or keys; `KnobSkin` draws it
    * `EndlessWheel` - A wheel without an end that reports its steps, turned with mouse, touch, mouse wheel or keys
    * `TextDisplay` - The display showing the sound source and the instrument
    * `PushSwitch` - A push button that switches something on and off, with a light showing the state
    * `ScrollNotches` - Counts the notches of the mouse wheel for `Knob` and `EndlessWheel`
    * `WindowFocus` - Tells `Knob`, `EndlessWheel` and `PushSwitch` to let go when the window loses the focus
    * `CanvasView` - Base of the views drawing on a canvas, with the grid, the glow and the scale of decibels
    * `SpectrumView` - Every sounding partial as a line at its own frequency
    * `ScopeView` - The waveform of both channels, triggered so it stands still
    * `InstrumentView` - Partials of the selected instrument and the course of a note
    * `NoteHistoryView`, `NotationView`, `MidiChannelView` - What the screens show while a MIDI device plays
    * `NoteHistory` - The keys played on the MIDI device in the last seconds
* `src/main/resources/name/ulbricht/synthesizer/` - View definition, style sheet and translations, and the
  window icons in `icons/`, generated
* `src/test/java/` - JUnit tests; none of them needs an audio device or a display.
  `ReadmeScreenshotTest` runs only with `-Dscreenshot=...` and renders `docs/screenshot.png`
* `docs/screenshot.png` - The picture at the top of this file, generated
* `src/packaging/` - The icons for `jpackage`, generated
* `tools/IconGenerator.java` - Draws the application icon and writes all icon files
* `config/checkstyle/checkstyle.xml` - Code style (Checkstyle)

## License

[MIT License](LICENSE)
