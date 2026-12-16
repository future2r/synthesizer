/// Polyphonic additive synthesizer with JavaFX.
module name.ulbricht.synthesizer {

    requires java.desktop;
    requires java.prefs;
    requires javafx.controls;
    requires javafx.fxml;

    // Only the JavaFX launcher needs access, to create the application class
    exports name.ulbricht.synthesizer to javafx.graphics;

    opens name.ulbricht.synthesizer.view to javafx.fxml;
}
