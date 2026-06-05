module org.example.compiladorc {
    requires javafx.controls;
    requires javafx.fxml;


    opens org.example.compiladorc to javafx.fxml;
    exports org.example.compiladorc;
}