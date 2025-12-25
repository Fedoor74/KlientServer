module org.example.klient {
    requires javafx.controls;
    requires javafx.fxml;

    requires org.kordamp.bootstrapfx.core;
    requires java.desktop;

    opens org.example.klient to javafx.fxml;
    exports org.example.klient;
}