package com.appds.salesdashboard;

import java.io.IOException;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;

/**
 * Entry point. Loads the hand-written FXML layout and shows it in a window.
 */
public class Main extends Application {

    @Override
    public void start(Stage stage) throws IOException {
        // FXMLLoader reads dashboard.fxml, builds the controls, and creates the controller
        FXMLLoader loader = new FXMLLoader(Main.class.getResource("dashboard.fxml"));
        Parent root = loader.load();

        // Size the window from the usable screen area (excludes the taskbar),
        // so it fits any resolution / Windows display-scaling setting
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        double width = Math.min(1400, screen.getWidth() * 0.9);
        double height = Math.min(860, screen.getHeight() * 0.9);

        Scene scene = new Scene(root, width, height);
        stage.setTitle("Vehicle Sales BI Dashboard");
        stage.setMinWidth(360);   // small enough for the phone-style layout (Milestone 6b)
        stage.setMinHeight(600);
        stage.setScene(scene);
        stage.centerOnScreen();
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
