package org.graded_classes.graded_attendance.controller.leaderboard;

import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

public class SeatingPlan implements Initializable {

    @FXML
    private VBox grade;

    @FXML
    private VBox room_no;

    @FXML
    private VBox subject;

    @FXML
    private VBox teacherView;

    @FXML
    private VBox timing;

    private final LinkedHashMap<String, ArrayList<DailyTimeTable>> seatingMap;

    public SeatingPlan(
            LinkedHashMap<String, ArrayList<DailyTimeTable>> seatingMap
    ) {
        this.seatingMap = seatingMap;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        seatingMap.values()
                .stream()
                .flatMap(ArrayList::stream)
                .forEach(this::addTimetableRow);
    }

    private void addTimetableRow(DailyTimeTable timetable) {
        String timeStyleClass = getTimeStyleClass(timetable.time());

        timing.getChildren().add(
                createCell(timetable.time(), timeStyleClass)
        );

        grade.getChildren().add(
                createCell(timetable.grade(), timeStyleClass)
        );

        room_no.getChildren().add(
                createCell(timetable.roomNo(), timeStyleClass)
        );

        subject.getChildren().add(
                createCell(timetable.subject(), timeStyleClass)
        );

        teacherView.getChildren().add(
                createCell(timetable.teacherName(), timeStyleClass)
        );
    }

    private HBox createCell(String text, String timeStyleClass) {
        Label label = new Label(text == null ? "" : text);
        label.setMaxWidth(Double.MAX_VALUE);
        label.setAlignment(Pos.CENTER);
        label.setWrapText(true);

        HBox cell = new HBox(label);
        cell.setAlignment(Pos.CENTER);
        cell.setMinWidth(120);
        cell.setMinHeight(46);

        cell.getStyleClass().addAll(
                "seating-cell",
                timeStyleClass
        );

        return cell;
    }

    private String getTimeStyleClass(String time) {
        if (time == null || time.isBlank()) {
            return "time-default";
        }

        String normalizedTime = time
                .strip()
                .replaceAll("\\s+", " ")
                .toUpperCase(Locale.ROOT);

        return switch (normalizedTime) {
            case "10:00 AM" -> "time-pink";
            case "11:00 AM" -> "time-green";
            case "4:00 PM"  -> "time-orange";
            case "4:45 PM"  -> "time-blue";
            case "5:30 PM"  -> "time-purple";
            case "6:15 PM"  -> "time-cyan";
            case "6:45 PM"  -> "time-yellow";
            default         -> "time-default";
        };
    }

    public LinkedHashMap<String, ArrayList<DailyTimeTable>> getSeatingMap() {
        return seatingMap;
    }
}