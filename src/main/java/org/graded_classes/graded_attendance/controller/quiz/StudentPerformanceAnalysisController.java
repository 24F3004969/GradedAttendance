package org.graded_classes.graded_attendance.controller.quiz;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.graded_classes.graded_attendance.Main;
import org.graded_classes.graded_attendance.controller.home.MainController;
import org.graded_classes.graded_attendance.controller.quiz.model.*;
import org.graded_classes.graded_attendance.data.Student;

import java.io.File;
import java.net.URL;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class StudentPerformanceAnalysisController implements Initializable {
    private Runnable onReportSaved;

    public VBox analysisRoot;
    public VBox analysisContent;
    public ScrollPane analysisScrollPane;
    @FXML
    private Label initialLabel;
    @FXML
    private Label studentNameLabel;
    @FXML
    private Label studentDetailsLabel;
    @FXML
    private Label overallPercentageLabel;
    @FXML
    private Label marksLabel;
    @FXML
    private Label accuracyLabel;
    @FXML
    private Label attemptRateLabel;
    @FXML
    private Label examCountLabel;
    @FXML
    private Label statusLabel;
    @FXML
    private Label statusDescriptionLabel;
    @FXML
    private ProgressBar accuracyProgress;
    @FXML
    private ProgressBar attemptProgress;
    @FXML
    private VBox statusCard;
    @FXML
    private BarChart<String, Number> topicBarChart;
    @FXML
    private PieChart answerPieChart;
    @FXML
    private LineChart<String, Number> examTrendChart;
    @FXML
    private TableView<TopicPerformanceRow> topicTable;
    @FXML
    private TableColumn<TopicPerformanceRow, String> topicColumn;
    @FXML
    private TableColumn<TopicPerformanceRow, Number> totalQuestionColumn;
    @FXML
    private TableColumn<TopicPerformanceRow, Number> attemptedColumn;
    @FXML
    private TableColumn<TopicPerformanceRow, Number> correctColumn;
    @FXML
    private TableColumn<TopicPerformanceRow, Number> wrongColumn;
    @FXML
    private TableColumn<TopicPerformanceRow, String> marksColumn;
    @FXML
    private TableColumn<TopicPerformanceRow, String> percentageColumn;
    @FXML
    private TableColumn<TopicPerformanceRow, String> remarkColumn;
    @FXML
    private Label strengthLabel;
    @FXML
    private Label weaknessLabel;
    @FXML
    private TextArea recommendationArea;
    @FXML
    private Button refreshButton;

    private String selectedEdNo;
    MainController mainController;
    String subject;
    ExamReport examReport;
    private File outputFolder;
    private Runnable onReportSkipped;
    private Consumer<Throwable> onReportFailed;
    private boolean automaticReportGeneration;

    public StudentPerformanceAnalysisController(MainController mainController, String subject, ExamReport examReport) {
        this.mainController = mainController;
        this.subject = subject;
        this.examReport = examReport;
    }

    /*
     * Replace this with your existing database connection method.
     */
    private Connection getConnection() throws SQLException {
        return mainController.gradedDataLoader.databaseLoader.getConnection();
    }

    @FXML
    private void initialize() {
        configureTable();
        configureCharts();
        clearDashboard();
    }

    private void configureTable() {
        topicColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().topicName()));
        totalQuestionColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue().totalQuestions()));
        attemptedColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue().attemptedQuestions()));
        correctColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue().correctAnswers()));
        wrongColumn.setCellValueFactory(data -> new ReadOnlyObjectWrapper<>(data.getValue().wrongAnswers()));
        marksColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().marksObtain() + " / " + data.getValue().totalMarks()));
        percentageColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(String.format("%.1f%%", data.getValue().percentage())));
        remarkColumn.setCellValueFactory(data -> new ReadOnlyStringWrapper(data.getValue().calculatedRemark()));
        percentageColumn.setCellFactory(column -> new PercentageCell());
        remarkColumn.setCellFactory(column -> new RemarkCell());
        topicTable.setRowFactory(table -> new TableRow<>() {
            @Override
            protected void updateItem(TopicPerformanceRow item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("strong-topic-row", "average-topic-row", "weak-topic-row");
                if (empty || item == null) {
                    return;
                }
                if (item.percentage() >= 75) {
                    getStyleClass().add("strong-topic-row");
                } else if (item.percentage() >= 50) {
                    getStyleClass().add("average-topic-row");
                } else {
                    getStyleClass().add("weak-topic-row");
                }
            }
        });
    }

    private void configureCharts() {
        topicBarChart.setAnimated(true);
        answerPieChart.setAnimated(true);
        examTrendChart.setAnimated(true);
    }

    /**
     * Call this method when the user selects a student.
     */
    public void loadStudent(String edNo) {
        if (edNo == null || edNo.isBlank()) {
            clearDashboard();
            return;
        }
        selectedEdNo = edNo.trim();
        loadAnalysisAsync(selectedEdNo);
    }

    @FXML
    private void refreshAnalysis() {
        if (selectedEdNo != null && !selectedEdNo.isBlank()) {
            loadAnalysisAsync(selectedEdNo);
        }
    }

    private void loadAnalysisAsync(String edNo) {
        refreshButton.setDisable(true);
        Task<StudentAnalysisData> task = new Task<>() {
            @Override
            protected StudentAnalysisData call() throws Exception {
                try {
                    Connection connection = getConnection();
                    StudentInfo student = loadStudentInfo(connection, edNo);
                    List<TopicPerformanceRow> topics = loadTopicPerformance(connection, edNo);
                    List<ExamPerformanceRow> exams = loadExamPerformance(connection, edNo);
                    return new StudentAnalysisData(student, topics, exams);
                } catch (SQLException e) {
                    throw new RuntimeException(e);
                }
            }
        };
        task.setOnSucceeded(event -> {
            StudentAnalysisData result = task.getValue();

            if (!Objects.equals(selectedEdNo, edNo)) {
                return;
            }

            displayAnalysis(result);
            refreshButton.setDisable(false);

            Platform.runLater(() -> {
                analysisRoot.applyCss();
                analysisRoot.layout();

                PauseTransition renderDelay =
                        new PauseTransition(Duration.seconds(1));

                renderDelay.setOnFinished(delayEvent -> {
                    analysisRoot.applyCss();
                    analysisContent.applyCss();

                    topicBarChart.applyCss();
                    answerPieChart.applyCss();
                    examTrendChart.applyCss();

                    topicBarChart.layout();
                    answerPieChart.layout();
                    examTrendChart.layout();

                    analysisContent.layout();
                    analysisRoot.layout();

                    String fileName = createReportFileName(edNo, subject);

                    examReport.savePaneAsPdf(
                            analysisRoot,
                            analysisContent,
                            analysisScrollPane,
                            fileName
                    );

                    if (onReportSaved != null) {
                        Platform.runLater(onReportSaved);
                    }
                });

                renderDelay.play();
            });
        });
        task.setOnFailed(event -> {
            refreshButton.setDisable(false);
            Throwable error = task.getException();
            error.printStackTrace();
            showError("Could not load student analysis", error == null ? "Unknown database error." : error.getMessage());
        });
        Thread thread = new Thread(task, "student-analysis-" + edNo);
        thread.setDaemon(true);
        thread.start();
    }

    private StudentInfo loadStudentInfo(Connection connection, String edNo) throws SQLException {
        /*
         * Change student_name, class and board column names if your
         * StudentData table uses different names.
         */
        String sql = """
                SELECT ed_no,
                       name,
                       class,
                       board
                FROM StudentData
                WHERE ed_no = ?
                LIMIT 1
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, edNo);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return new StudentInfo(edNo, "Unknown Student", "", "");
                }
                return new StudentInfo(resultSet.getString("ed_no"), resultSet.getString("name"), resultSet.getString("class"), resultSet.getString("board"));
            }
        }
    }

    private List<TopicPerformanceRow> loadTopicPerformance(Connection connection, String edNo) throws SQLException {
        String sql = """
                SELECT topic_id,
                       topic_name,
                       SUM(total_questions) AS total_questions,
                       SUM(attempted_questions) AS attempted_questions,
                       SUM(correct_answers) AS correct_answers,
                       SUM(wrong_answers) AS wrong_answers,
                       SUM(marks_obtain) AS marks_obtain,
                       SUM(total_marks) AS total_marks
                FROM TopicWiseScoreCard
                WHERE ed_no = ? and subject=?
                GROUP BY topic_id, topic_name
                ORDER BY topic_name COLLATE NOCASE
                """;
        List<TopicPerformanceRow> rows = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, edNo);
            statement.setString(2, subject);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    rows.add(new TopicPerformanceRow(resultSet.getInt("topic_id"), resultSet.getString("topic_name"), resultSet.getInt("total_questions"), resultSet.getInt("attempted_questions"), resultSet.getInt("correct_answers"), resultSet.getInt("wrong_answers"), resultSet.getInt("marks_obtain"), resultSet.getInt("total_marks"), null));
                }
            }
        }
        return rows;
    }

    private List<ExamPerformanceRow> loadExamPerformance(Connection connection, String edNo) throws SQLException {
        String sql = """
                SELECT sc.exam_id,
                       sc.subject,
                       sc.topic_name,
                       sc.marks_obtain,
                       sc.total_marks,
                       es.exam_date
                FROM ScoreCard sc
                LEFT JOIN ExamScheduler es
                       ON es.exam_id = sc.exam_id
                WHERE sc.ed_no = ?
                and sc.subject=?
                ORDER BY
                    CASE
                        WHEN es.exam_date IS NULL THEN 1
                        ELSE 0
                    END,
                    es.exam_date,
                    sc.exam_id
                """;
        List<ExamPerformanceRow> rows = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, edNo);
            statement.setString(2, subject);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    int examId = resultSet.getInt("exam_id");
                    String subject = safeText(resultSet.getString("subject"));
                    String date = safeText(resultSet.getString("exam_date"));
                    String label;
                    if (!subject.isBlank()) {
                        label = subject + " #" + examId;
                    } else {
                        label = "Exam #" + examId;
                    }
                    rows.add(new ExamPerformanceRow(examId, label, date, resultSet.getInt("marks_obtain"), resultSet.getInt("total_marks")));
                }
            }
        }
        return rows;
    }

    private void displayAnalysis(StudentAnalysisData data) {
        StudentInfo student = data.student();
        List<TopicPerformanceRow> topics = data.topics();
        List<ExamPerformanceRow> exams = data.exams();
        displayStudent(student);
        displaySummary(topics, exams);
        displayTopicChart(topics);
        displayPieChart(topics);
        displayExamTrend(exams);
        displayTopicTable(topics);
        displayWrittenAnalysis(topics);
    }

    private void displayStudent(StudentInfo student) {
        studentNameLabel.setText(student.studentName());
        String details = String.join(" • ", List.of(student.edNo(), student.className(), student.board()).stream().filter(value -> value != null && !value.isBlank()).toList());
        studentDetailsLabel.setText(details);
        initialLabel.setText(createInitials(student.studentName()));
    }

    private void displaySummary(List<TopicPerformanceRow> topics, List<ExamPerformanceRow> exams) {
        int obtainedMarks = exams.stream().mapToInt(ExamPerformanceRow::marksObtain).sum();
        int totalMarks = exams.stream().mapToInt(ExamPerformanceRow::totalMarks).sum();
        int totalQuestions = topics.stream().mapToInt(TopicPerformanceRow::totalQuestions).sum();
        int attempted = topics.stream().mapToInt(TopicPerformanceRow::attemptedQuestions).sum();
        int correct = topics.stream().mapToInt(TopicPerformanceRow::correctAnswers).sum();
        double percentage = calculatePercentage(obtainedMarks, totalMarks);
        double accuracy = calculatePercentage(correct, attempted);
        double attemptRate = calculatePercentage(attempted, totalQuestions);
        marksLabel.setText(obtainedMarks + " / " + totalMarks);
        overallPercentageLabel.setText(String.format("%.1f%%", percentage));
        accuracyLabel.setText(String.format("%.1f%%", accuracy));
        attemptRateLabel.setText(String.format("%.1f%%", attemptRate));
        examCountLabel.setText(String.valueOf(exams.size()));
        accuracyProgress.setProgress(clampProgress(accuracy / 100.0));
        attemptProgress.setProgress(clampProgress(attemptRate / 100.0));
        updateStatus(percentage, exams.isEmpty());
    }

    private void updateStatus(double percentage, boolean noExams) {
        statusCard.getStyleClass().removeAll("status-excellent", "status-good", "status-average", "status-weak");
        if (noExams) {
            statusLabel.setText("No Data");
            statusDescriptionLabel.setText("No examination result available");
            return;
        }
        if (percentage >= 85) {
            statusLabel.setText("Excellent");
            statusDescriptionLabel.setText("Outstanding overall performance");
            statusCard.getStyleClass().add("status-excellent");
        } else if (percentage >= 70) {
            statusLabel.setText("Good");
            statusDescriptionLabel.setText("Consistent academic performance");
            statusCard.getStyleClass().add("status-good");
        } else if (percentage >= 50) {
            statusLabel.setText("Average");
            statusDescriptionLabel.setText("Improvement is possible");
            statusCard.getStyleClass().add("status-average");
        } else {
            statusLabel.setText("Needs Support");
            statusDescriptionLabel.setText("Focused revision is required");
            statusCard.getStyleClass().add("status-weak");
        }
    }

    private void displayTopicChart(List<TopicPerformanceRow> topics) {
        topicBarChart.getData().clear();
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        topics.stream().sorted(Comparator.comparingDouble(TopicPerformanceRow::percentage).reversed()).limit(12).forEach(topic -> {
            XYChart.Data<String, Number> data = new XYChart.Data<>(shorten(topic.topicName(), 18), topic.percentage());
            series.getData().add(data);
        });
        topicBarChart.getData().add(series);
        Platform.runLater(() -> series.getData().forEach(data -> {
            Node node = data.getNode();
            if (node == null) {
                return;
            }
            double value = data.getYValue().doubleValue();
            if (value >= 75) {
                node.getStyleClass().add("strong-bar");
            } else if (value >= 50) {
                node.getStyleClass().add("average-bar");
            } else {
                node.getStyleClass().add("weak-bar");
            }
            Tooltip.install(node, new Tooltip(data.getXValue() + ": " + String.format("%.1f%%", value)));
        }));
    }

    private void displayPieChart(List<TopicPerformanceRow> topics) {
        int total = topics.stream().mapToInt(TopicPerformanceRow::totalQuestions).sum();
        int correct = topics.stream().mapToInt(TopicPerformanceRow::correctAnswers).sum();
        int wrong = topics.stream().mapToInt(TopicPerformanceRow::wrongAnswers).sum();
        int unattempted = Math.max(0, total - correct - wrong);
        answerPieChart.getData().setAll(new PieChart.Data("Correct", correct), new PieChart.Data("Wrong", wrong), new PieChart.Data("Unattempted", unattempted));
        Platform.runLater(() -> {
            for (PieChart.Data data : answerPieChart.getData()) {
                if (data.getNode() == null) {
                    continue;
                }
                data.getNode().getStyleClass().add(switch (data.getName()) {
                    case "Correct" -> "correct-pie";
                    case "Wrong" -> "wrong-pie";
                    default -> "unattempted-pie";
                });
                Tooltip.install(data.getNode(), new Tooltip(data.getName() + ": " + (int) data.getPieValue()));
            }
        });
    }

    private void displayExamTrend(List<ExamPerformanceRow> exams) {
        examTrendChart.getData().clear();
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        for (ExamPerformanceRow exam : exams) {
            XYChart.Data<String, Number> point = new XYChart.Data<>(exam.examLabel(), exam.percentage());
            series.getData().add(point);
        }
        examTrendChart.getData().add(series);
        Platform.runLater(() -> series.getData().forEach(data -> {
            if (data.getNode() == null) {
                return;
            }
            Tooltip.install(data.getNode(), new Tooltip(data.getXValue() + "\n" + String.format("%.1f%%", data.getYValue().doubleValue())));
        }));
    }

    private void displayTopicTable(List<TopicPerformanceRow> topics) {
        topicTable.getItems().setAll(topics.stream().sorted(Comparator.comparingDouble(TopicPerformanceRow::percentage)).toList());
    }

    private void displayWrittenAnalysis(List<TopicPerformanceRow> topics) {
        List<TopicPerformanceRow> strongTopics = topics.stream().filter(topic -> topic.percentage() >= 75).sorted(Comparator.comparingDouble(TopicPerformanceRow::percentage).reversed()).toList();
        List<TopicPerformanceRow> weakTopics = topics.stream().filter(topic -> topic.percentage() < 50).sorted(Comparator.comparingDouble(TopicPerformanceRow::percentage)).toList();
        strengthLabel.setText(strongTopics.isEmpty() ? "No topic has reached the 75% strength threshold." : strongTopics.stream().limit(5).map(topic -> topic.topicName() + " (" + String.format("%.0f%%", topic.percentage()) + ")").collect(Collectors.joining(", ")));
        weaknessLabel.setText(weakTopics.isEmpty() ? "No significant learning gap was identified." : weakTopics.stream().limit(5).map(topic -> topic.topicName() + " (" + String.format("%.0f%%", topic.percentage()) + ")").collect(Collectors.joining(", ")));
        recommendationArea.setText(createRecommendation(topics, weakTopics));
    }

    private String createRecommendation(List<TopicPerformanceRow> topics, List<TopicPerformanceRow> weakTopics) {
        if (topics.isEmpty()) {
            return "Generate topic-wise examination results to receive " + "a detailed recommendation.";
        }
        int totalQuestions = topics.stream().mapToInt(TopicPerformanceRow::totalQuestions).sum();
        int attempted = topics.stream().mapToInt(TopicPerformanceRow::attemptedQuestions).sum();
        int correct = topics.stream().mapToInt(TopicPerformanceRow::correctAnswers).sum();
        double attemptRate = calculatePercentage(attempted, totalQuestions);
        double accuracy = calculatePercentage(correct, attempted);
        List<String> recommendations = new ArrayList<>();
        if (!weakTopics.isEmpty()) {
            String weakestNames = weakTopics.stream().limit(3).map(TopicPerformanceRow::topicName).collect(Collectors.joining(", "));
            recommendations.add("Prioritize revision of " + weakestNames + ".");
        }
        if (attemptRate < 75) {
            recommendations.add("The attempt rate is low. Practise timed tests " + "and question selection.");
        }
        if (accuracy < 60) {
            recommendations.add("Accuracy needs improvement. Review incorrect " + "answers before attempting additional tests.");
        } else if (accuracy >= 85) {
            recommendations.add("Accuracy is strong. The next focus should be " + "speed and higher-difficulty questions.");
        }
        if (recommendations.isEmpty()) {
            recommendations.add("Performance is balanced. Continue mixed-topic " + "practice and weekly revision tests.");
        }
        return String.join(" ", recommendations);
    }

    private void clearDashboard() {
        studentNameLabel.setText("Select a student");
        studentDetailsLabel.setText("Enrollment number • Class • Board");
        initialLabel.setText("ST");
        overallPercentageLabel.setText("0.0%");
        marksLabel.setText("0 / 0");
        accuracyLabel.setText("0%");
        attemptRateLabel.setText("0%");
        examCountLabel.setText("0");
        accuracyProgress.setProgress(0);
        attemptProgress.setProgress(0);
        statusLabel.setText("No Data");
        statusDescriptionLabel.setText("Select a student to view analysis");
        topicBarChart.getData().clear();
        answerPieChart.getData().clear();
        examTrendChart.getData().clear();
        topicTable.getItems().clear();
        strengthLabel.setText("No strong topics identified.");
        weaknessLabel.setText("No learning gaps identified.");
        recommendationArea.setText("Select a student to generate recommendations.");
    }

    private double calculatePercentage(int obtained, int total) {
        if (total <= 0) {
            return 0;
        }
        return obtained * 100.0 / total;
    }

    private double clampProgress(double progress) {
        return Math.max(0, Math.min(1, progress));
    }

    private String createInitials(String name) {
        if (name == null || name.isBlank()) {
            return "ST";
        }
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }

    private String shorten(String value, int maxLength) {
        if (value == null) {
            return "Unknown";
        }
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength - 1) + "…";
    }

    private String safeText(String value) {
        return value == null ? "" : value;
    }

    private void showError(String header, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Student Analysis");
        alert.setHeaderText(header);
        alert.setContentText(message);
        alert.show();
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        initialize();
    }

    private record StudentInfo(String edNo, String studentName, String className, String board) {
    }

    private record StudentAnalysisData(StudentInfo student, List<TopicPerformanceRow> topics,
                                       List<ExamPerformanceRow> exams) {
    }

    private static class PercentageCell extends TableCell<TopicPerformanceRow, String> {
        @Override
        protected void updateItem(String value, boolean empty) {
            super.updateItem(value, empty);
            getStyleClass().removeAll("percentage-strong", "percentage-average", "percentage-weak");
            if (empty || value == null) {
                setText(null);
                return;
            }
            setText(value);
            TopicPerformanceRow row = getTableRow().getItem();
            if (row == null) {
                return;
            }
            if (row.percentage() >= 75) {
                getStyleClass().add("percentage-strong");
            } else if (row.percentage() >= 50) {
                getStyleClass().add("percentage-average");
            } else {
                getStyleClass().add("percentage-weak");
            }
        }
    }

    private static class RemarkCell extends TableCell<TopicPerformanceRow, String> {
        @Override
        protected void updateItem(String value, boolean empty) {
            super.updateItem(value, empty);
            getStyleClass().removeAll("remark-strong", "remark-average", "remark-weak");
            if (empty || value == null) {
                setText(null);
                return;
            }
            setText(value);
            TopicPerformanceRow row = getTableRow().getItem();
            if (row == null) {
                return;
            }
            if (row.percentage() >= 75) {
                getStyleClass().add("remark-strong");
            } else if (row.percentage() >= 50) {
                getStyleClass().add("remark-average");
            } else {
                getStyleClass().add("remark-weak");
            }
        }
    }

    public void setOutputFolder(File outputFolder) {
        this.outputFolder = outputFolder;
        this.automaticReportGeneration = true;
    }

    public void setOnReportSaved(Runnable callback) {
        this.onReportSaved = callback;
        this.automaticReportGeneration = true;
    }

    public void setOnReportSkipped(Runnable callback) {
        this.onReportSkipped = callback;
        this.automaticReportGeneration = true;
    }

    public void setOnReportFailed(
            Consumer<Throwable> callback
    ) {
        this.onReportFailed = callback;
        this.automaticReportGeneration = true;
    }

    private String createReportFileName(String edNo, String subject) {
        Student student = mainController.gradedDataLoader.getStudentData().get(edNo);
        String safeEdNo = edNo.replaceAll("[^a-zA-Z0-9._-]", "_");
        String safeSubject = subject.replaceAll("[^a-zA-Z0-9._-]", "_");

        return Main.getRootPath() + "\\jhf543trfht\\" + "StudentAnalysis_"
                + safeEdNo + "_" + student.name() + "_" + student._class()
                + "_"
                + safeSubject
                + ".pdf";
    }
}