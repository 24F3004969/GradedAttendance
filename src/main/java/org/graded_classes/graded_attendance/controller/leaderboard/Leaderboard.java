package org.graded_classes.graded_attendance.controller.leaderboard;


import atlantafx.base.util.Animations;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.graded_classes.graded_attendance.R;
import org.graded_classes.graded_attendance.controller.home.MainController;

import java.net.URL;
import java.util.List;
import java.util.ResourceBundle;

import static org.graded_classes.graded_attendance.controller.leaderboard.LeaderView.getNameFix;

public class Leaderboard implements Initializable {
    public Text title;
    public Label level3Point;
    public Label level1Point;
    public Label level2Point;
    @FXML
    private VBox board;

    @FXML
    private Label level2Name, level1Name, level3Name;

    StudentDataLoader studentDataLoader;
    MainController mainController;

    public Leaderboard(StudentDataLoader studentDataLoader, MainController mainController) {
        this.studentDataLoader = studentDataLoader;
        this.mainController = mainController;
    }

    List<StudentScore> listOfStudent;

    @Override
    public void initialize(URL url, ResourceBundle resourceBundle) {
        listOfStudent = studentDataLoader.getSortedStudentList();
        level1Name.setText(getNameFix(listOfStudent.get(0).getName()));
        level2Name.setText(getNameFix(listOfStudent.get(1).getName()));
        level3Name.setText(getNameFix(listOfStudent.get(2).getName()));
        level1Point.setText((long) (listOfStudent.get(0).points()) + " Points");
        level2Point.setText((long) (listOfStudent.get(1).points()) + " Points");
        level3Point.setText((long) (listOfStudent.get(2).points()) + " Points");
        startLoop();
    }

    int roundingIndex = 5;

    private void startLoop() {

        Timeline cycle = new Timeline(
                new KeyFrame(Duration.ZERO, e -> addItems()),
                new KeyFrame(Duration.seconds(15), e -> removeItems()),
                new KeyFrame(Duration.seconds(0), e -> removeItems())
        );

        cycle.setCycleCount(Animation.INDEFINITE);
        cycle.play();
    }

    private void addItems() {
        for (int i = roundingIndex; i <= roundingIndex + 4; i++) {
            StudentScore studentScore = listOfStudent.get(i);
            int index = i - 4;

            Timeline delay = new Timeline(
                    new KeyFrame(Duration.millis(150 * index), ev -> {

                        var msg = mainController.gradedFxmlLoader.createView(R.leader_view, new LeaderView(
                                studentScore, index + 3
                        ));

                        board.getChildren().add(msg);
                        board.setFillWidth(true);
                        board.setMinHeight(300);
                        Platform.runLater(() -> {
                            Animations.slideInLeft(msg, Duration.millis(250)).playFromStart();
                        });

                    })
            );

            delay.play();
        }
        roundingIndex = roundingIndex + 4 <= 20 ? roundingIndex + 5 : 5;
    }

    private void removeItems() {

        for (Node node : board.getChildren()) {

            Platform.runLater(() -> {
                var out = Animations.slideOutRight(node, Duration.millis(150));

                out.setOnFinished(e -> board.getChildren().remove(node));

                out.playFromStart();
            });
        }
    }
}
