package org.graded_classes.graded_attendance;

import atlantafx.base.theme.NordDark;
import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import com.dlsc.atlantafx.themes.ArmyDark;
import com.dlsc.atlantafx.themes.WinterDark;
import com.dlsc.atlantafx.themes.WinterLight;
import com.dlsc.atlantafx.themes.Yacht;
import com.dlsc.gemsfx.util.GemsFXAtlantaFX;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import org.bytedeco.javacpp.Loader;
import org.bytedeco.opencv.opencv_java;
import org.graded_classes.graded_attendance.components.LatexView;
import org.graded_classes.graded_attendance.controller.home.MainController;

import java.io.IOException;
import java.util.Objects;

public class Main extends Application {
    public static AppMode appMode = AppMode.DEV;
    static {
        Loader.load(opencv_java.class);
        System.setProperty("atlantafx", "true");
    }
    @Override
    public void start(Stage stage) throws IOException {
        LatexView latexView=new LatexView();
        latexView.setFormula("\\");
        FXMLLoader fxmlLoader = new FXMLLoader(GradedResourceLoader.loadURL("fxml/main_layout.fxml"));
        fxmlLoader.setControllerFactory(_ -> new MainController(stage));
        Parent root = fxmlLoader.load();
        var scene = new Scene(root);
        stage.setTitle("GradeEd Management");
        Application.setUserAgentStylesheet(new PrimerDark().getUserAgentStylesheet());
        GemsFXAtlantaFX.applyTo(root);
        stage.setScene(scene);
        stage.getIcons().add(new Image(GradedResourceLoader.load("icons/app_icon.png")));
        stage.setOnCloseRequest(_ -> System.exit(1));
        stage.centerOnScreen();
        stage.show();
    }

    public static void main(String[] args) {
        if (args.length == 0) {
            appMode = AppMode.PRODUCTION;
        } else if (Objects.equals(args[0], "dev")) {
            appMode = AppMode.DEV;
        }
        Application.launch(Main.class);
    }

    public static String getRootPath() {
        return System.getProperty("user.home") + "\\My Drive\\";
    }
}

