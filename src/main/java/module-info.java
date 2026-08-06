module name.ulbricht.synthesizer {

    requires java.desktop;
    requires javafx.controls;
    requires javafx.fxml;
    requires transitive javafx.graphics;

    exports name.ulbricht.synthesizer;

    opens name.ulbricht.synthesizer.view to javafx.fxml;
}
