# Synthesizer

Polyphonic additive synthesizer with Java 27 and JavaFX 27, built with FXML and the MVVM pattern.

![Synthesizer: a C major chord on the organ, three screens with its partials, waveform and instrument sheet above the display, the wheels and the knobs, and the keyboard with the four pressed keys](docs/screenshot.png)

The application renders every note itself as a sum of sines and continuously feeds small blocks of samples to the audio
system. Instead of its own sound, the keyboard can play a MIDI device.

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
