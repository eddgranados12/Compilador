package org.example.compiladorc;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;

public class MainApp extends Application {
    @Override
    public void start(Stage primaryStage) throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/org/example/compiladorC/main.fxml"));
        Scene scene = new Scene(loader.load(), 1400, 900);
        scene.getStylesheets().add(getClass().getResource("/org/example/compiladorC/styles.css").toExternalForm());

        primaryStage.setTitle("⬡ NovLang IDE — Analizador Léxico");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(1100);
        primaryStage.setMinHeight(700);
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}