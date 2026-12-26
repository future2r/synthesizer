# Synthesizer

Polyphonic additive synthesizer with Java 27 and JavaFX 27, built with FXML and the MVVM pattern.

![Synthesizer: a C major chord on the organ, three screens with its partials, waveform and instrument sheet above the display, the wheels and the knobs, and the keyboard with the four pressed keys](docs/screenshot.png)

The window looks like the front panel of a synthesizer: three screens on which the sound can be watched,
below them a display with two endless wheels, knobs and a switch for the settings, and at the bottom the full keyboard of a piano.
Notes are played with the mouse or with several fingers at once. The sound is not played from files: the application renders
every note itself and continuously feeds small blocks of samples to the audio system. Instead of its own sound, the
keyboard can play a MIDI device.

## Requirements

JDK 27 as `JAVA_HOME` (Maven runs on it) and as a toolchain in `~/.m2/toolchains.xml` (compiling, tests, running and
packaging use it).

The application needs an audio output; without one it shows a message and exits. Building and testing do not.

## Build and run

| Command | Result |
|---|---|
| `./mvnw verify` | Compiles (warnings are errors), checks the code style with Checkstyle, runs the tests, checks the Javadoc for completeness |
| `./mvnw compile exec:exec` | Starts the synthesizer |
| `./mvnw -Ppackage package` | Runtime image (`target/image`), application folder (`target/dist/Synthesizer`) and its ZIP |

## The Keyboard

* The borders between the white keys are rounded to whole pixels first, and the width of a key is derived from the two
  borders around it. Rounding a position and a width on their own would leave gaps between some of the keys.
* The black keys lie above the white ones in the scene graph, so the search for the key under the pointer goes through
  the keys from the last one to the first.
* Pointer and fingers are tracked on the keyboard as a whole, because a drag would otherwise stay with the key it started
  on. Every finger is followed by the identifier of its touch point; mouse events derived from touches are ignored, as a
  touch would play its note twice otherwise. A key several fingers rest on keeps its note until the last one has left.
* Note names are part of the translation: the semitones English calls **A#** and **B** are called **B** and **H** in German.

Instrument and concert pitch apply to the notes played from then on, sounding notes keep theirs.

## Watching the Sound

Partials and waveform **glow after** like the phosphor of a tube: the picture is darkened a little before the next one is
drawn, by an amount that follows from the time passed and not from the number of pictures.

**Partials** shows every sounding partial at its own frequency. It is read from the synthesizer, not computed from the
output: at 48 kHz a 2048 point transform has bins 23.4 Hz apart, while the partials of the lowest key are 27.5 Hz apart.
Finer bins need a window of 170 ms, longer than the sixteenth partial of a piano sounds. The price is that this picture
cannot show aliasing. Both scales are logarithmic, so an exponential decay becomes an even slide and a decay time can be
read off the picture. The hue of a partial follows the pitch class of its note.

**Waveform** shows the samples written to the audio output, taken after the limiter. The picture is **triggered** on the
steepest rising zero crossing of the sum of both channels, and each pixel column shows the minimum and the maximum of the
signal across it, sampled at fractional positions that keep their distance to the trigger. Otherwise the curve would jump
with every frame. The time scale follows the lowest sounding partial.

**Instrument** needs no audio: everything in it follows from the partials of the selected instrument. A stiff piano string
has partials slightly above the whole multiples, but they are numbered as multiples.

### Getting the Data out of the Render Loop

Two mechanisms, because there are two kinds of data, and neither may block the audio thread.

`WaveformBuffer` carries a stream of samples. The writer appends without any memory barrier and makes
the whole block visible with a single volatile write at the end, so the cost in the render loop is one
store per block instead of one per sample. Its capacity covers a full period of the lowest partial plus the
longest window shown.

`SpectrumSnapshot` carries a picture of a state rather than a stream, and that changes what it takes. A
single buffer would tear, because the writer overwrites the same places every block and the display
would read the frequency of one partial together with the level of another. Three buffers in turn solve
it: the writer fills one, publishes it with a single volatile write and moves on, so the buffer just
published is not touched for two more blocks. Reading the fields of the voices directly from the user
interface thread would be a data race instead, because access to a `double` is not guaranteed atomic
without `volatile`.

An `AnimationTimer` drives the redraw in step with the frames the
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
`javax.sound.midi` that accepts messages is offered, except the sequencers.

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
screens therefore show the notes played and the values sent instead of partials and waveform.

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

A release is a commit whose POM carries the version without `-SNAPSHOT`, with a tag `vX.Y.Z` on it (numbers only, as
jpackage requires). The property `app.version` never has the suffix and must already be the release version. To release
`1.0.0` from an up-to-date `main` without local changes (the quotes are for PowerShell):

```
./mvnw versions:set "-DnewVersion=1.0.0" "-DgenerateBackupPoms=false"
./mvnw verify
git commit -am "Release 1.0.0"
git tag v1.0.0
./mvnw versions:set "-DnewVersion=1.0.1-SNAPSHOT" "-DgenerateBackupPoms=false"
./mvnw versions:set-property "-Dproperty=app.version" "-DnewVersion=1.0.1" "-DgenerateBackupPoms=false"
./mvnw verify
git commit -am "Start development of 1.0.1"
git push origin main v1.0.0
```

The tag starts `release.yml`, which stops if the tag, the project version and `app.version` differ. It builds, tests
and publishes a GitHub release with unsigned ZIPs for Windows and Linux (x64). Afterwards, complete the release notes on
GitHub: the generated ones list only pull requests. If the workflow fails because of the code, fix it and release the
next version instead of moving the tag.

## License

[MIT License](LICENSE)
