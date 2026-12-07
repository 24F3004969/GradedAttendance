package org.graded_classes.graded_attendance.controller.leaderboard;

import atlantafx.base.theme.Styles;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class LeaderboardController {

    @FXML private TextField searchField;
    @FXML private ComboBox<String> classFilter;
    @FXML private ComboBox<String> subjectFilter;
    @FXML private ComboBox<String> periodFilter;
    @FXML private Button refreshButton;

    @FXML private Label participantsLabel;
    @FXML private Label topScoreLabel;
    @FXML private Label averageLabel;
    @FXML private Label highPerformersLabel;
    @FXML private Label resultCountLabel;

    @FXML private VBox firstCard;
    @FXML private VBox secondCard;
    @FXML private VBox thirdCard;
    @FXML private Label firstInitials;
    @FXML private Label firstName;
    @FXML private Label firstDetails;
    @FXML private Label firstScore;
    @FXML private Label secondInitials;
    @FXML private Label secondName;
    @FXML private Label secondDetails;
    @FXML private Label secondScore;
    @FXML private Label thirdInitials;
    @FXML private Label thirdName;
    @FXML private Label thirdDetails;
    @FXML private Label thirdScore;

    @FXML private TableView<LeaderboardEntry> leaderboardTable;
    @FXML private TableColumn<LeaderboardEntry, Number> rankColumn;
    @FXML private TableColumn<LeaderboardEntry, String> studentColumn;
    @FXML private TableColumn<LeaderboardEntry, String> enrollmentColumn;
    @FXML private TableColumn<LeaderboardEntry, String> classColumn;
    @FXML private TableColumn<LeaderboardEntry, String> subjectColumn;
    @FXML private TableColumn<LeaderboardEntry, String> marksColumn;
    @FXML private TableColumn<LeaderboardEntry, Double> percentageColumn;
    @FXML private TableColumn<LeaderboardEntry, Trend> trendColumn;

    private final ObservableList<LeaderboardEntry> allEntries = FXCollections.observableArrayList();
    private FilteredList<LeaderboardEntry> filteredEntries;

    @FXML
    private void initialize() {
        refreshButton.getStyleClass().add(Styles.ACCENT);

        classFilter.setItems(FXCollections.observableArrayList("All classes", "Class 7", "Class 8", "Class 9", "Class 10"));
        subjectFilter.setItems(FXCollections.observableArrayList("All subjects", "Mathematics", "Physics", "Chemistry", "Biology", "English"));
        periodFilter.setItems(FXCollections.observableArrayList("This exam", "This month", "This term", "All time"));
        classFilter.getSelectionModel().selectFirst();
        subjectFilter.getSelectionModel().selectFirst();
        periodFilter.getSelectionModel().select("This exam");

        configureTable();
        filteredEntries = new FilteredList<>(allEntries, item -> true);
        leaderboardTable.setItems(filteredEntries);

        searchField.textProperty().addListener((obs, oldValue, newValue) -> applyFilters());
        classFilter.valueProperty().addListener((obs, oldValue, newValue) -> applyFilters());
        subjectFilter.valueProperty().addListener((obs, oldValue, newValue) -> applyFilters());

        // Remove this sample block and call setEntries(...) with records from ScoreCard.
        setEntries(List.of(
                new LeaderboardEntry("ED-008", "Aarav Sharma", "Class 8", "Mathematics", 77, 80, Trend.UP),
                new LeaderboardEntry("ED-021", "Zoya Khan", "Class 8", "Mathematics", 74, 80, Trend.UP),
                new LeaderboardEntry("ED-014", "Rehan Ahmed", "Class 8", "Mathematics", 71, 80, Trend.SAME),
                new LeaderboardEntry("ED-003", "Ananya Das", "Class 8", "Mathematics", 68, 80, Trend.UP),
                new LeaderboardEntry("ED-032", "Kabir Singh", "Class 8", "Mathematics", 65, 80, Trend.DOWN),
                new LeaderboardEntry("ED-012", "Meera Kumari", "Class 8", "Mathematics", 61, 80, Trend.UP),
                new LeaderboardEntry("ED-026", "Aditya Roy", "Class 8", "Mathematics", 56, 80, Trend.SAME)
        ));
    }

    private void configureTable() {
        rankColumn.setCellValueFactory(cell ->
                new ReadOnlyObjectWrapper<>(leaderboardTable.getItems().indexOf(cell.getValue()) + 1));
        studentColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().studentName()));
        enrollmentColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().enrollmentNo()));
        classColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().className()));
        subjectColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().subject()));
        marksColumn.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().marksObtained() + " / " + cell.getValue().totalMarks()));
        percentageColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().percentage()));
        trendColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().trend()));

        rankColumn.setCellFactory(column -> new TableCell<>() {
            private final Label label = new Label();
            { label.getStyleClass().add("rank-label"); }
            @Override protected void updateItem(Number rank, boolean empty) {
                super.updateItem(rank, empty);
                if (empty || rank == null) { setGraphic(null); return; }
                label.setText("#" + rank.intValue());
                setGraphic(label);
            }
        });

        studentColumn.setCellFactory(column -> new TableCell<>() {
            @Override protected void updateItem(String name, boolean empty) {
                super.updateItem(name, empty);
                setText(empty ? null : name);
                setStyle(empty ? "" : "-fx-font-weight: 700;");
            }
        });

        percentageColumn.setCellFactory(column -> new TableCell<>() {
            private final Label label = new Label();
            @Override protected void updateItem(Double score, boolean empty) {
                super.updateItem(score, empty);
                label.getStyleClass().setAll("score-label");
                if (empty || score == null) { setGraphic(null); return; }
                label.setText(String.format(Locale.ENGLISH, "%.1f%%", score));
                label.getStyleClass().add(score >= 75 ? "score-high" : score >= 50 ? "score-medium" : "score-low");
                setGraphic(label);
            }
        });

        trendColumn.setCellFactory(column -> new TableCell<>() {
            private final Label label = new Label();
            @Override protected void updateItem(Trend trend, boolean empty) {
                super.updateItem(trend, empty);
                if (empty || trend == null) { setGraphic(null); return; }
                switch (trend) {
                    case UP -> { label.setText("↑ Rising"); label.getStyleClass().setAll("trend-up"); }
                    case DOWN -> { label.setText("↓ Falling"); label.getStyleClass().setAll("trend-down"); }
                    case SAME -> { label.setText("→ Stable"); label.getStyleClass().setAll("trend-same"); }
                }
                setGraphic(label);
            }
        });

        leaderboardTable.setRowFactory(table -> new TableRow<>() {
            @Override protected void updateItem(LeaderboardEntry item, boolean empty) {
                super.updateItem(item, empty);
                setOpacity(empty ? 0 : 1);
            }
        });
    }

    /** Call this method with data loaded from ScoreCard/DiagnosticScoreCard. */
    public void setEntries(List<LeaderboardEntry> entries) {
        allEntries.setAll(entries.stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparingDouble(LeaderboardEntry::percentage).reversed()
                        .thenComparing(LeaderboardEntry::studentName, String.CASE_INSENSITIVE_ORDER))
                .toList());
        refreshFilterOptions();
        applyFilters();
    }

    private void refreshFilterOptions() {
        String selectedClass = classFilter.getValue();
        String selectedSubject = subjectFilter.getValue();

        var classes = FXCollections.<String>observableArrayList("All classes");
        allEntries.stream().map(LeaderboardEntry::className).distinct().sorted().forEach(classes::add);
        classFilter.setItems(classes);

        var subjects = FXCollections.<String>observableArrayList("All subjects");
        allEntries.stream().map(LeaderboardEntry::subject).distinct().sorted().forEach(subjects::add);
        subjectFilter.setItems(subjects);

        classFilter.getSelectionModel().select(classes.contains(selectedClass) ? selectedClass : "All classes");
        subjectFilter.getSelectionModel().select(subjects.contains(selectedSubject) ? selectedSubject : "All subjects");
    }

    private void applyFilters() {
        if (filteredEntries == null) return;
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String selectedClass = classFilter.getValue();
        String selectedSubject = subjectFilter.getValue();

        filteredEntries.setPredicate(entry -> {
            boolean matchesSearch = query.isBlank()
                    || entry.studentName().toLowerCase(Locale.ROOT).contains(query)
                    || entry.enrollmentNo().toLowerCase(Locale.ROOT).contains(query);
            boolean matchesClass = selectedClass == null || selectedClass.equals("All classes")
                    || entry.className().equals(selectedClass);
            boolean matchesSubject = selectedSubject == null || selectedSubject.equals("All subjects")
                    || entry.subject().equals(selectedSubject);
            return matchesSearch && matchesClass && matchesSubject;
        });

        leaderboardTable.sort();
        updateDashboard();
    }

    private void updateDashboard() {
        List<LeaderboardEntry> visible = filteredEntries.stream()
                .sorted(Comparator.comparingDouble(LeaderboardEntry::percentage).reversed())
                .toList();

        participantsLabel.setText(String.valueOf(visible.size()));
        double top = visible.stream().mapToDouble(LeaderboardEntry::percentage).max().orElse(0);
        double average = visible.stream().mapToDouble(LeaderboardEntry::percentage).average().orElse(0);
        long above75 = visible.stream().filter(e -> e.percentage() >= 75).count();
        topScoreLabel.setText(formatPercent(top));
        averageLabel.setText(formatPercent(average));
        highPerformersLabel.setText(String.valueOf(above75));
        resultCountLabel.setText("Showing " + visible.size() + (visible.size() == 1 ? " student" : " students"));

        updatePodium(visible.size() > 0 ? visible.get(0) : null, firstInitials, firstName, firstDetails, firstScore);
        updatePodium(visible.size() > 1 ? visible.get(1) : null, secondInitials, secondName, secondDetails, secondScore);
        updatePodium(visible.size() > 2 ? visible.get(2) : null, thirdInitials, thirdName, thirdDetails, thirdScore);
    }

    private void updatePodium(LeaderboardEntry entry, Label initials, Label name, Label details, Label score) {
        if (entry == null) {
            initials.setText("--");
            name.setText("Waiting for result");
            details.setText("--");
            score.setText("0%");
            return;
        }
        initials.setText(toInitials(entry.studentName()));
        name.setText(entry.studentName());
        details.setText(entry.className() + "  •  " + entry.subject());
        score.setText(formatPercent(entry.percentage()));
    }

    @FXML
    private void clearFilters() {
        searchField.clear();
        classFilter.getSelectionModel().select("All classes");
        subjectFilter.getSelectionModel().select("All subjects");
        periodFilter.getSelectionModel().select("This exam");
        applyFilters();
    }

    @FXML
    private void refreshLeaderboard() {
        // Replace with your asynchronous database reload, then call setEntries(result).
        applyFilters();
        refreshButton.setText("Updated");
        refreshButton.setDisable(true);
        javafx.animation.PauseTransition pause = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(1.2));
        pause.setOnFinished(e -> { refreshButton.setText("Refresh"); refreshButton.setDisable(false); });
        pause.play();
    }

    private String formatPercent(double value) {
        return String.format(Locale.ENGLISH, "%.1f%%", value);
    }

    private String toInitials(String name) {
        if (name == null || name.isBlank()) return "--";
        String[] parts = name.trim().split("\\s+");
        String first = parts[0].substring(0, 1);
        String second = parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : "";
        return (first + second).toUpperCase(Locale.ROOT);
    }

    public enum Trend { UP, DOWN, SAME }

    public record LeaderboardEntry(
            String enrollmentNo,
            String studentName,
            String className,
            String subject,
            int marksObtained,
            int totalMarks,
            Trend trend
    ) {
        public LeaderboardEntry {
            enrollmentNo = Objects.requireNonNullElse(enrollmentNo, "");
            studentName = Objects.requireNonNullElse(studentName, "Unknown student");
            className = Objects.requireNonNullElse(className, "--");
            subject = Objects.requireNonNullElse(subject, "--");
            trend = Objects.requireNonNullElse(trend, Trend.SAME);
            if (marksObtained < 0 || totalMarks < 0 || marksObtained > totalMarks) {
                throw new IllegalArgumentException("Marks must satisfy 0 <= obtained <= total");
            }
        }
        public double percentage() {
            return totalMarks == 0 ? 0 : (marksObtained * 100.0) / totalMarks;
        }
    }
}
