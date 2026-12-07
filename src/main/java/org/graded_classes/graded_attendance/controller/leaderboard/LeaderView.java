package org.graded_classes.graded_attendance.controller.leaderboard;

import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;

import java.net.URL;
import java.util.Locale;
import java.util.ResourceBundle;

public class LeaderView implements Initializable {

    private final StudentScore studentScore;
    @FXML
    private Label classNo;

    @FXML
    private Label initialsLabel;

    @FXML
    private Label level;

    @FXML
    private Label name;

    @FXML
    private Label no;

    @FXML
    private Label percentageLabel;

    @FXML
    private Label point;

    @FXML
    private HBox rootCard;
    final long MAX_POINT = 500;
    @FXML
    private ProgressBar scoreProgress;
    int index;

    public LeaderView(StudentScore studentScore, int index) {
        this.studentScore = studentScore;
        this.index = index;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        no.setText(index + "");
        point.setText(String.valueOf((long) studentScore.points()));
        name.setText(getNameFix(studentScore.name()));
        percentageLabel.setText(((long)( studentScore.points() / MAX_POINT * 100)) + "%");
        scoreProgress.setProgress(studentScore.points() / 100);
        classNo.setText(studentScore.grade());
        initialsLabel.setText(getInitials(studentScore.name()));
    }

    public static String getNameFix(String name) {
        name=name.toLowerCase();
        String[] ap = name.split(" ");
        StringBuilder newName = new StringBuilder();
        for (var n : ap) {
            if (!n.isBlank())
                newName.append(Character.toUpperCase(n.charAt(0))).append(n.substring(1)).append(" ");
        }
        return newName.toString();
    }

    public static String getInitials(String name) {
        // Handle null or empty input safely
        if (name == null || name.trim().isEmpty()) {
            return "";
        }

        // Remove leading/trailing spaces and split by one or more whitespace characters
        String[] words = name.trim().split("\\s+");

        // Case 1: Two or more words -> First character of the first two words
        if (words.length >= 2) {
            char firstInitial = words[0].charAt(0);
            char secondInitial = words[1].charAt(0);
            return ("" + firstInitial + secondInitial).toUpperCase();
        }

        // Case 2: Single word -> First two characters (or full name if length < 2)
        String singleWord = words[0];
        if (singleWord.length() < 2) {
            return singleWord.toUpperCase();
        }

        return singleWord.substring(0, 2).toUpperCase();
    }
}
