package org.graded_classes.graded_attendance.controller.quiz;

import atlantafx.base.controls.RingProgressIndicator;
import com.dlsc.gemsfx.DialogPane;
import com.dlsc.gemsfx.SVGImageView;
import com.dlsc.gemsfx.SearchField;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.graded_classes.graded_attendance.GradedResourceLoader;
import org.graded_classes.graded_attendance.Main;
import org.graded_classes.graded_attendance.R;
import org.graded_classes.graded_attendance.controller.home.MainController;
import org.graded_classes.graded_attendance.data.Student;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Collectors;

public class ExamReport implements Initializable {

    private static final String REPORT_DIRECTORY = Main.getRootPath() + File.separator + "jhf543trfht";

    private static final List<String> ANALYSIS_SUBJECTS = List.of("Math", "Physics", "Chemistry", "Biology");

    private final MainController mainController;

    @FXML
    private Text avatar;

    @FXML
    private Label class_of;

    @FXML
    private Label grade;

    @FXML
    private Label marks_obtain;

    @FXML
    private Label name_class;

    @FXML
    private Label remarks;

    @FXML
    private Label roll_no;

    @FXML
    private Label total_marks;

    @FXML
    private Label overAllRemark;

    @FXML
    private Label totalRemark;

    @FXML
    private Label rank;

    @FXML
    private SVGImageView icons;

    @FXML
    private RingProgressIndicator allSubjectPercentage;

    @FXML
    private VBox report;

    @FXML
    private VBox mathResult;

    @FXML
    private VBox physicsResult;

    @FXML
    private VBox biologyResult;

    @FXML
    private VBox chemistryResult;

    @FXML
    private VBox englishResult;

    @FXML
    private HBox performanceLayer;

    @FXML
    private SearchField<String> search;

    @FXML
    private Button generateAllReportsButton;

    private final ObservableList<String> studentData = FXCollections.observableArrayList();

    private final Map<String, VBox> subjectBoxes = new LinkedHashMap<>();

    private final VBox dialogContent = new VBox();
    private final ProgressBar generation = new ProgressBar();
    private final ScrollPane listOfGenerated = new ScrollPane();
    private final VBox sentItems = new VBox();

    private LinkedHashMap<String, Student> data;

    private boolean batchGenerationRunning;
    private int generatedMainReports;
    private int skippedMainReports;
    private int generatedSubjectReports;
    private int skippedSubjectReports;

    public ExamReport(MainController mainController) {
        this.mainController = mainController;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        icons.setSvgUrl(GradedResourceLoader.load("icons/my-logo.svg"));

        data = mainController.gradedDataLoader.getStudentData();

        studentData.setAll(createStudentSearchList(data.values()));

        search.setSuggestionProvider(request -> {
            String searchText = request.getUserText().trim().toLowerCase(Locale.ROOT);
            return studentData.stream().filter(student -> student.toLowerCase(Locale.ROOT).
                    contains(searchText)).collect(Collectors.toList());
        });

        search.setOnCommit(this::generateReport);

        dialogContent.getChildren().setAll(generation, listOfGenerated);

        subjectBoxes.put("Math", mathResult);
        subjectBoxes.put("Physics", physicsResult);
        subjectBoxes.put("Chemistry", chemistryResult);
        subjectBoxes.put("Biology", biologyResult);
        subjectBoxes.put("English", englishResult);

        resetSubjectBoxes();
    }

    /*
     * ==========================================================
     * ONE-BUTTON COMPLETE REPORT GENERATION
     * ==========================================================
     */

    @FXML
    private void generateAllReports() {
        if (batchGenerationRunning) {
            return;
        }

        if (data == null || data.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "No Students", "No student data is available.");
            return;
        }

        File outputFolder = new File(REPORT_DIRECTORY);

        if (!outputFolder.exists() && !outputFolder.mkdirs()) {
            showAlert(Alert.AlertType.ERROR, "Unable to Create Folder", "The report folder could not be created:\n" + outputFolder.getAbsolutePath());
            return;
        }

        batchGenerationRunning = true;
        generateAllReportsButton.setDisable(true);

        generatedMainReports = 0;
        skippedMainReports = 0;
        generatedSubjectReports = 0;
        skippedSubjectReports = 0;

        generation.progressProperty().unbind();
        generation.setProgress(0);

        listOfGenerated.setContent(new Label("Starting report generation..."));

        dialogWhileGeneration("Report Generation", "Generating overall and subject reports");

        List<Map.Entry<String, Student>> students = new ArrayList<>(data.entrySet());

        generateStudentReports(students, 0, outputFolder);
    }

    private void generateStudentReports(List<Map.Entry<String, Student>> students, int studentIndex, File outputFolder) {
        requireFxThread();

        if (!batchGenerationRunning) {
            return;
        }

        if (studentIndex >= students.size()) {
            finishBatchGeneration(students.size());
            return;
        }

        Map.Entry<String, Student> entry = students.get(studentIndex);

        String roll = entry.getKey();
        Student student = entry.getValue();

        updateGenerationDisplay(studentIndex, students.size(), "Generating overall report for " + roll);

        if (roll == null || roll.isBlank() || student == null) {
            skippedMainReports++;
            generateStudentReports(students, studentIndex + 1, outputFolder);
            return;
        }

        String studentSearchValue = roll + " " + student.name();

        try {
            int result = generateReport(studentSearchValue);

            if (result == 1) {
                File mainReportFile = new File(outputFolder, safeFileName(roll) + "_" + student.name() + "_"
                        + student._class() + "_report.pdf");
                savePaneAsPdf(report, mainReportFile.getAbsolutePath());
                generatedMainReports++;
            } else {
                skippedMainReports++;
            }

            generateSubjectReport(students, studentIndex, roll, 0, outputFolder);

        } catch (Throwable throwable) {
            failBatchGeneration("Failed to generate reports for " + roll + ".", throwable);
        }
    }

    private void generateSubjectReport(List<Map.Entry<String, Student>> students, int studentIndex, String roll, int subjectIndex, File outputFolder) {
        requireFxThread();

        if (!batchGenerationRunning) {
            return;
        }

        if (subjectIndex >= ANALYSIS_SUBJECTS.size()) {
            Platform.runLater(() -> generateStudentReports(students, studentIndex + 1, outputFolder));
            return;
        }

        String subject = ANALYSIS_SUBJECTS.get(subjectIndex);

        updateGenerationDisplay(studentIndex, students.size(), "Generating " + subject + " analysis for " + roll);

        openAnalysis(
                subject,
                roll,
                outputFolder,

                // PDF saved successfully.
                () -> {
                    generatedSubjectReports++;
                    Platform.runLater(() -> generateSubjectReport(students, studentIndex, roll, subjectIndex + 1, outputFolder));
                },

                // Student has no records for this subject.
                () -> {
                    skippedSubjectReports++;
                    System.out.println("Skipped " + subject + " for " + roll + ": no matching records.");
                    Platform.runLater(() -> generateSubjectReport(students, studentIndex, roll, subjectIndex + 1, outputFolder));
                },

                // Actual error.
                throwable -> failBatchGeneration("Failed to generate " + subject + " analysis for " + roll + ".", throwable)
        );
    }

    private void updateGenerationDisplay(int studentIndex, int totalStudents, String message) {
        double progress = totalStudents == 0 ? 1 : (double) studentIndex / totalStudents;

        generation.setProgress(progress);
        listOfGenerated.setContent(new Label(message));

        System.out.println(message);
    }

    private void finishBatchGeneration(int totalStudents) {
        requireFxThread();

        batchGenerationRunning = false;
        generateAllReportsButton.setDisable(false);

        generation.setProgress(1);

        listOfGenerated.setContent(new Label("All reports have been processed."));

        showAlert(
                Alert.AlertType.INFORMATION,
                "Reports Generated",
                """
                        Report generation completed.
                        
                        Students processed: %d
                        Overall reports generated: %d
                        Overall reports skipped: %d
                        Subject reports generated: %d
                        Subject reports skipped: %d
                        
                        Reports saved in:
                        %s
                        """.formatted(totalStudents, generatedMainReports, skippedMainReports, generatedSubjectReports, skippedSubjectReports, REPORT_DIRECTORY)
        );
    }

    private void failBatchGeneration(String message, Throwable throwable) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> failBatchGeneration(message, throwable));
            return;
        }

        batchGenerationRunning = false;
        generateAllReportsButton.setDisable(false);

        if (throwable != null) {
            throwable.printStackTrace();
        }

        String reason = throwable == null || throwable.getMessage() == null || throwable.getMessage().isBlank() ? "An unknown error occurred." : throwable.getMessage();

        listOfGenerated.setContent(new Label("Report generation failed."));

        showAlert(Alert.AlertType.ERROR, "Report Generation Failed", message + "\n\n" + reason);
    }

    /*
     * ==========================================================
     * SUBJECT ANALYSIS VIEW
     * ==========================================================
     */

    private void openAnalysis(String subject, String roll, File outputFolder, Runnable afterSaved, Runnable afterSkipped, Consumer<Throwable> afterFailed) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> openAnalysis(subject, roll, outputFolder, afterSaved, afterSkipped, afterFailed));
            return;
        }

        try {
            StudentPerformanceAnalysisController controller = new StudentPerformanceAnalysisController(mainController, subject, this);

            Node view = mainController.gradedFxmlLoader.createView(R.student_performance_analysis, controller);

            controller.setOutputFolder(outputFolder);
            controller.setOnReportSaved(afterSaved);
            controller.setOnReportSkipped(afterSkipped);
            controller.setOnReportFailed(afterFailed);

            mainController.modalPane.show(view);

            /*
             * Let the modal view enter its Scene before loading data.
             */
            Platform.runLater(() -> {
                try {
                    controller.loadStudent(roll);
                } catch (Throwable throwable) {
                    afterFailed.accept(throwable);
                }
            });

        } catch (Throwable throwable) {
            afterFailed.accept(throwable);
        }
    }

    @FXML
    private void analysis(MouseEvent event) {
        Object currentTarget = event.getSource();

        if (!(currentTarget instanceof VBox source)) {
            return;
        }

        String selectedStudent = search.getText();

        if (selectedStudent == null || selectedStudent.isBlank()) {
            showAlert(Alert.AlertType.WARNING, "No Student Selected", "Please select a student first.");
            return;
        }

        String[] parts = selectedStudent.trim().split("\\s+", 2);

        String roll = parts[0];

        try {
            StudentPerformanceAnalysisController controller = new StudentPerformanceAnalysisController(mainController, source.getId(), this);

            Node view = mainController.gradedFxmlLoader.createView(R.student_performance_analysis, controller);

            mainController.modalPane.show(view);

            Platform.runLater(() -> controller.loadStudent(roll));

        } catch (Throwable throwable) {
            throwable.printStackTrace();
            showAlert(Alert.AlertType.ERROR, "Analysis Failed", getThrowableMessage(throwable));
        }
    }

    /*
     * ==========================================================
     * OVERALL STUDENT REPORT
     * ==========================================================
     */

    private int generateReport(String selectedStudent) {
        if (selectedStudent == null || selectedStudent.isBlank()) {
            return -1;
        }

        String[] studentParts = selectedStudent.trim().split("\\s+", 2);

        if (studentParts.length < 2) {
            showError("Invalid Student Selection", "Expected the student in this format:\n" + "enrollment-number student-name");
            return -1;
        }

        String roll = studentParts[0].trim();
        String selectedName = studentParts[1].trim();

        Student student = data.get(roll);

        if (student == null) {
            showError("Student Not Found", "No student record was found for " + roll + ".");
            return -1;
        }

        String studentName = student.name() == null || student.name().isBlank() ? selectedName : student.name();

        resetSubjectBoxes();

        LinkedHashMap<String, StudentRank> resultList = getClassRank(student._class());

        String sql = """
                SELECT
                    TRIM(subject) AS subject,
                    COUNT(*) AS exam_count,
                    COALESCE(SUM(marks_obtain), 0) AS total_obtained,
                    COALESCE(SUM(total_marks), 0) AS total_possible,
                    COALESCE(AVG(marks_obtain), 0) AS average_marks
                FROM ScoreCard
                WHERE ed_no = ?
                GROUP BY TRIM(subject)
                ORDER BY TRIM(subject)
                """;

        Map<String, SubjectScoreSummary> subjectWiseResult = new LinkedHashMap<>();

        var connection = mainController.gradedDataLoader.databaseLoader.getConnection();

        try (var preparedStatement = connection.prepareStatement(sql)) {

            preparedStatement.setString(1, roll);

            try (var resultSet = preparedStatement.executeQuery()) {

                while (resultSet.next()) {
                    String normalizedSubject = normalizeSubject(resultSet.getString("subject"));
                    int examCount = resultSet.getInt("exam_count");
                    int totalObtained = resultSet.getInt("total_obtained");
                    int totalPossible = resultSet.getInt("total_possible");
                    double averageMarks = resultSet.getDouble("average_marks");
                    double percentage = calculatePercentage(totalObtained, totalPossible);

                    SubjectScoreSummary summary = new SubjectScoreSummary(normalizedSubject, examCount, totalObtained, totalPossible, averageMarks, percentage);

                    subjectWiseResult.merge(normalizedSubject, summary, this::mergeSubjectSummaries);
                }
            }

            if (subjectWiseResult.isEmpty()) {
                report.setVisible(false);
                report.setManaged(false);
                System.out.println("No ScoreCard records found for roll number: " + roll);
                return -1;
            }

            avatar.setText(getNameAbbreviation(studentName));
            name_class.setText(studentName);
            roll_no.setText("Roll No. " + roll);
            class_of.setText("Class " + student._class());

            Set<String> displayedSubjects = new LinkedHashSet<>();

            double overallObtained = 0;
            double overallPossible = 0;

            for (SubjectScoreSummary summary : subjectWiseResult.values()) {

                overallObtained += summary.totalObtained();
                overallPossible += summary.totalPossible();

                VBox subjectBox = subjectBoxes.get(summary.subject());

                if (subjectBox == null) {
                    System.err.println("No report VBox exists for subject: " + summary.subject());
                    continue;
                }

                displayedSubjects.add(summary.subject());
                showSubjectBox(subjectBox);

                GradeResult subjectGrade = getGrade(summary.percentage());

                plotData(subjectBox, summary.percentage() / 100.0, summary.totalObtained() + "/" + summary.totalPossible(), subjectGrade.grade());
            }

            updateSubjectBoxVisibility(displayedSubjects);

            double overallPercentage = calculatePercentage(overallObtained, overallPossible);

            allSubjectPercentage.setProgress(clampProgress(overallPercentage / 100.0));

            marks_obtain.setText(formatNumber(overallObtained));

            total_marks.setText(" / " + formatNumber(overallPossible));

            GradeResult overallGrade = getGrade(overallPercentage);

            grade.setText(overallGrade.grade());

            StudentRank studentRank = resultList.get(roll);

            rank.setText(studentRank == null ? "None" : String.valueOf(studentRank.rank()));

            overAllRemark.setText(overallGrade.remark());
            totalRemark.setText(overallGrade.remark());
            remarks.setText(overallGrade.teacherRemark());

            report.setManaged(true);
            report.setVisible(true);

            report.applyCss();
            report.layout();

            return 1;

        } catch (SQLException exception) {
            report.setVisible(false);
            report.setManaged(false);

            exception.printStackTrace();

            showError("Unable to Generate Report", "The score data for " + roll + " could not be loaded.\n\n" + exception.getMessage());

            return -1;
        }
    }

    private void resetSubjectBoxes() {
        for (VBox subjectBox : subjectBoxes.values()) {
            showSubjectBox(subjectBox);
            clearSubjectBox(subjectBox);
        }
    }

    private void updateSubjectBoxVisibility(Set<String> availableSubjects) {
        for (Map.Entry<String, VBox> entry : subjectBoxes.entrySet()) {
            boolean available = availableSubjects.contains(entry.getKey());
            entry.getValue().setVisible(available);
            entry.getValue().setManaged(available);
        }
    }

    private void showSubjectBox(VBox subjectBox) {
        if (subjectBox == null) {
            return;
        }
        subjectBox.setManaged(true);
        subjectBox.setVisible(true);
    }

    private void clearSubjectBox(VBox subjectBox) {
        if (subjectBox == null) {
            return;
        }

        RingProgressIndicator percentageIndicator = lookupRingProgressIndicator(subjectBox, "#percentage");
        Label marksLabel = lookupLabel(subjectBox, "#marks");
        Label gradeLabel = lookupLabel(subjectBox, "#garde");

        if (gradeLabel == null) {
            gradeLabel = lookupLabel(subjectBox, "#grade");
        }

        if (percentageIndicator != null) {
            percentageIndicator.setProgress(0);
        }
        if (marksLabel != null) {
            marksLabel.setText("0/0");
        }
        if (gradeLabel != null) {
            gradeLabel.setText("-");
        }
    }

    private void plotData(VBox subjectBox, double progress, String marksText, String gradeText) {
        if (subjectBox == null) {
            return;
        }

        subjectBox.applyCss();
        subjectBox.layout();

        RingProgressIndicator percentageIndicator = lookupRingProgressIndicator(subjectBox, "#percentage");
        Label marksLabel = lookupLabel(subjectBox, "#marks");
        Label gradeLabel = lookupLabel(subjectBox, "#garde");

        if (gradeLabel == null) {
            gradeLabel = lookupLabel(subjectBox, "#grade");
        }

        if (percentageIndicator != null) {
            percentageIndicator.setProgress(clampProgress(progress));
        }
        if (marksLabel != null) {
            marksLabel.setText(marksText);
        }
        if (gradeLabel != null) {
            gradeLabel.setText(gradeText);
        }
    }

    private RingProgressIndicator lookupRingProgressIndicator(VBox subjectBox, String selector) {
        Node node = subjectBox.lookup(selector);
        if (node instanceof RingProgressIndicator indicator) {
            return indicator;
        }
        return null;
    }

    private Label lookupLabel(VBox subjectBox, String selector) {
        Node node = subjectBox.lookup(selector);
        if (node instanceof Label label) {
            return label;
        }
        return null;
    }

    /*
     * ==========================================================
     * SUBJECT NORMALIZATION AND GRADING
     * ==========================================================
     */

    private String normalizeSubject(String subject) {
        if (subject == null || subject.isBlank()) {
            return "Unknown";
        }

        String normalized = subject.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");

        return switch (normalized) {
            case "math", "maths", "mathematics", "mathematic" -> "Math";
            case "physics", "physic", "phy" -> "Physics";
            case "chemistry", "chemical science", "chem" -> "Chemistry";
            case "biology", "biological science", "bio" -> "Biology";
            case "english", "english language", "eng" -> "English";
            default -> toDisplayCase(subject);
        };
    }

    private String toDisplayCase(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }

        String[] words = value.trim().split("\\s+");

        StringBuilder result = new StringBuilder();

        for (String word : words) {
            if (word.isBlank()) {
                continue;
            }

            if (!result.isEmpty()) {
                result.append(' ');
            }

            result.append(Character.toUpperCase(word.charAt(0)));

            if (word.length() > 1) {
                result.append(word.substring(1).toLowerCase(Locale.ROOT));
            }
        }

        return result.toString();
    }

    private SubjectScoreSummary mergeSubjectSummaries(SubjectScoreSummary first, SubjectScoreSummary second) {
        int examCount = first.examCount() + second.examCount();
        int totalObtained = first.totalObtained() + second.totalObtained();
        int totalPossible = first.totalPossible() + second.totalPossible();
        double averageMarks = examCount == 0 ? 0 : totalObtained * 1.0 / examCount;
        double percentage = calculatePercentage(totalObtained, totalPossible);

        return new SubjectScoreSummary(first.subject(), examCount, totalObtained, totalPossible, averageMarks, percentage);
    }

    private double calculatePercentage(double obtained, double possible) {
        if (possible <= 0) {
            return 0;
        }

        double percentage = obtained * 100.0 / possible;

        if (Double.isNaN(percentage) || Double.isInfinite(percentage)) {
            return 0;
        }

        return Math.max(0, Math.min(100, percentage));
    }

    private double clampProgress(double progress) {
        if (Double.isNaN(progress) || Double.isInfinite(progress)) {
            return 0;
        }
        return Math.max(0, Math.min(1, progress));
    }

    private String formatNumber(double number) {
        if (number == Math.rint(number)) {
            return String.valueOf((long) number);
        }
        return String.format(Locale.ROOT, "%.2f", number);
    }

    private String getNameAbbreviation(String name) {
        if (name == null || name.isBlank()) {
            return "";
        }

        String[] parts = name.trim().split("\\s+");

        if (parts.length > 1) {
            return (String.valueOf(parts[0].charAt(0)) + parts[parts.length - 1].charAt(0)).toUpperCase(Locale.ROOT);
        }

        String firstName = parts[0];

        if (firstName.length() >= 2) {
            return firstName.substring(0, 2).toUpperCase(Locale.ROOT);
        }

        return firstName.toUpperCase(Locale.ROOT);
    }

    private List<String> createStudentSearchList(Collection<Student> students) {
        List<String> result = new ArrayList<>();

        if (students == null) {
            return result;
        }

        for (Student student : students) {
            if (student == null) {
                continue;
            }
            result.add(student.ed_no() + " " + student.name());
        }

        return result;
    }

    /*
     * ==========================================================
     * RANKING
     * ==========================================================
     */

    public LinkedHashMap<String, StudentRank> getClassRank(String className) {

        String sql = """
                WITH StudentTotals AS
                (
                    SELECT
                        sd.ed_no,
                        sd.name,
                        sd.class AS student_class,
                        COUNT(sc.exam_id) AS exams_count,
                        COALESCE(SUM(sc.marks_obtain), 0)
                            AS total_obtained,
                        COALESCE(SUM(sc.total_marks), 0)
                            AS total_possible,
                
                        CASE
                            WHEN COALESCE(
                                SUM(sc.total_marks), 0
                            ) = 0
                            THEN 0
                            ELSE
                                COALESCE(
                                    SUM(sc.marks_obtain), 0
                                ) * 100.0
                                / SUM(sc.total_marks)
                        END AS percentage
                
                    FROM StudentData sd
                
                    LEFT JOIN ScoreCard sc
                        ON sc.ed_no = sd.ed_no
                
                    WHERE sd.class = ?
                
                    GROUP BY
                        sd.ed_no,
                        sd.name,
                        sd.class
                ),
                
                EligibleStudents AS
                (
                    SELECT *
                    FROM StudentTotals
                    WHERE percentage >= 40
                )
                
                SELECT
                    DENSE_RANK() OVER (
                        ORDER BY percentage DESC
                    ) AS student_rank,
                
                    ed_no,
                    name,
                    student_class,
                    exams_count,
                    total_obtained,
                    total_possible,
                    percentage
                
                FROM EligibleStudents
                
                ORDER BY
                    student_rank,
                    name
                """;

        LinkedHashMap<String, StudentRank> rankedStudents = new LinkedHashMap<>();

        var connection = mainController.gradedDataLoader.databaseLoader.getConnection();

        try (var preparedStatement = connection.prepareStatement(sql)) {

            preparedStatement.setString(1, className);

            try (var resultSet = preparedStatement.executeQuery()) {

                while (resultSet.next()) {
                    double percentage = resultSet.getDouble("percentage");

                    GradeResult gradeResult = getGrade(Math.max(0, Math.min(100, percentage)));

                    StudentRank studentRank = new StudentRank(
                            resultSet.getInt("student_rank"),
                            resultSet.getString("ed_no"),
                            resultSet.getString("name"),
                            resultSet.getString("student_class"),
                            resultSet.getInt("exams_count"),
                            resultSet.getInt("total_obtained"),
                            resultSet.getInt("total_possible"),
                            percentage,
                            gradeResult.grade(),
                            gradeResult.teacherRemark()
                    );

                    rankedStudents.put(studentRank.edNo(), studentRank);
                }
            }

        } catch (SQLException exception) {
            throw new RuntimeException("Unable to calculate ranking for class: " + className, exception);
        }

        return rankedStudents;
    }

    public GradeResult getGrade(double percentage) {
        if (Double.isNaN(percentage) || Double.isInfinite(percentage) || percentage < 0 || percentage > 100) {
            throw new IllegalArgumentException("Percentage must be between 0 and 100. Found: " + percentage);
        }

        if (percentage >= 90) {
            return new GradeResult("A+", "Outstanding", "Exceptional performance. Keep up the excellent work.");
        }
        if (percentage >= 80) {
            return new GradeResult("A", "Excellent", "Excellent work. Continue striving for even greater achievement.");
        }
        if (percentage >= 70) {
            return new GradeResult("B+", "Very Good", "Very good performance. With consistent effort, you can achieve excellence.");
        }
        if (percentage >= 60) {
            return new GradeResult("B", "Good", "Good progress. Continue practising to strengthen your understanding.");
        }
        if (percentage >= 50) {
            return new GradeResult("C", "Satisfactory", "Satisfactory performance. More regular practice will help you improve.");
        }
        if (percentage >= 40) {
            return new GradeResult("D", "Needs Improvement", "You have shown some understanding, but focused effort is needed.");
        }
        if (percentage >= 33) {
            return new GradeResult("E", "Passed", "You have passed, but you should revise the fundamentals and practise regularly.");
        }

        return new GradeResult("F", "Failed", "You need significant improvement. Please seek guidance and work consistently.");
    }

    /*
     * ==========================================================
     * PDF CREATION
     * ==========================================================
     */

    void savePaneAsPdf(VBox pane, String outputFile) {
        requireFxThread();

        if (pane == null) {
            throw new IllegalArgumentException("Report pane cannot be null.");
        }

        pane.applyCss();
        pane.layout();

        SnapshotParameters parameters = new SnapshotParameters();

        parameters.setTransform(new Scale(3, 3));
        parameters.setFill(Color.WHITE);

        WritableImage image = pane.snapshot(parameters, null);

        PDRectangle pageSize = new PDRectangle((float) image.getWidth(), (float) image.getHeight());

        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(pageSize);
            document.addPage(page);

            PDImageXObject pdfImage = LosslessFactory.createFromImage(document, SwingFXUtils.fromFXImage(image, null));

            try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                contentStream.drawImage(pdfImage, 0, 0, pageSize.getWidth(), pageSize.getHeight());
            }

            ensureParentDirectory(outputFile);
            document.save(outputFile);

            System.out.println("High-quality PDF saved: " + outputFile);

        } catch (IOException exception) {
            throw new RuntimeException("Failed to save PDF: " + outputFile, exception);
        }
    }

    void savePaneAsPdf(VBox analysisRoot, VBox analysisContent, ScrollPane analysisScrollPane, String outputFile) {
        requireFxThread();

        if (analysisRoot == null || analysisContent == null || analysisScrollPane == null) {
            throw new IllegalArgumentException("Analysis root, content and ScrollPane cannot be null.");
        }

        double oldScrollMinHeight = analysisScrollPane.getMinHeight();
        double oldScrollPrefHeight = analysisScrollPane.getPrefHeight();
        double oldScrollMaxHeight = analysisScrollPane.getMaxHeight();
        double oldVvalue = analysisScrollPane.getVvalue();
        ScrollPane.ScrollBarPolicy oldVbarPolicy = analysisScrollPane.getVbarPolicy();
        double oldRootMinHeight = analysisRoot.getMinHeight();
        double oldRootPrefHeight = analysisRoot.getPrefHeight();
        double oldRootMaxHeight = analysisRoot.getMaxHeight();

        try {
            if (analysisRoot.getScene() != null) {
                Parent sceneRoot = analysisRoot.getScene().getRoot();
                sceneRoot.applyCss();
                sceneRoot.layout();
            }

            analysisRoot.applyCss();
            analysisContent.applyCss();
            analysisRoot.layout();
            analysisContent.layout();

            double contentWidth = analysisScrollPane.getViewportBounds().getWidth();

            if (contentWidth <= 0) {
                contentWidth = analysisContent.getWidth();
            }
            if (contentWidth <= 0) {
                contentWidth = analysisScrollPane.getWidth();
            }
            if (contentWidth <= 0) {
                contentWidth = analysisContent.prefWidth(-1);
            }

            double contentHeight = analysisContent.prefHeight(contentWidth);
            contentHeight = Math.max(contentHeight, analysisContent.getLayoutBounds().getHeight());
            contentHeight = Math.ceil(contentHeight);

            if (contentWidth <= 0 || contentHeight <= 0) {
                throw new IllegalStateException("The analysis content has not been laid out. Calculated size: " + contentWidth + " x " + contentHeight);
            }

            double scrollPaneHeight = contentHeight + analysisScrollPane.snappedTopInset() + analysisScrollPane.snappedBottomInset() + 4;

            analysisScrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            analysisScrollPane.setVvalue(0);
            analysisScrollPane.setMinHeight(scrollPaneHeight);
            analysisScrollPane.setPrefHeight(scrollPaneHeight);
            analysisScrollPane.setMaxHeight(scrollPaneHeight);

            analysisRoot.setMinHeight(Region.USE_PREF_SIZE);
            analysisRoot.setMaxHeight(Region.USE_PREF_SIZE);

            analysisRoot.applyCss();
            analysisRoot.autosize();
            analysisRoot.layout();

            double rootWidth = Math.max(analysisRoot.getWidth(), analysisRoot.prefWidth(-1));
            double rootHeight = analysisRoot.prefHeight(rootWidth);

            rootHeight = Math.max(rootHeight, analysisRoot.getLayoutBounds().getHeight());

            rootWidth = Math.ceil(rootWidth);
            rootHeight = Math.ceil(rootHeight);

            analysisRoot.setPrefHeight(rootHeight);
            analysisRoot.resize(rootWidth, rootHeight);

            analysisRoot.applyCss();
            analysisRoot.layout();

            SnapshotParameters parameters = new SnapshotParameters();

            parameters.setTransform(new Scale(3, 3));
            parameters.setFill(Color.WHITE);

            WritableImage image = analysisRoot.snapshot(parameters, null);

            PDRectangle pageSize = new PDRectangle((float) image.getWidth(), (float) image.getHeight());

            try (PDDocument document = new PDDocument()) {
                PDPage page = new PDPage(pageSize);
                document.addPage(page);

                BufferedImage bufferedImage = SwingFXUtils.fromFXImage(image, null);

                PDImageXObject pdfImage = LosslessFactory.createFromImage(document, bufferedImage);

                try (PDPageContentStream contentStream = new PDPageContentStream(document, page)) {
                    contentStream.drawImage(pdfImage, 0, 0, pageSize.getWidth(), pageSize.getHeight());
                }

                ensureParentDirectory(outputFile);
                document.save(outputFile);

                System.out.println("Complete PDF saved: " + outputFile);
            }

        } catch (IOException exception) {
            throw new RuntimeException("Failed to save PDF: " + outputFile, exception);

        } finally {
            analysisScrollPane.setMinHeight(oldScrollMinHeight);
            analysisScrollPane.setPrefHeight(oldScrollPrefHeight);
            analysisScrollPane.setMaxHeight(oldScrollMaxHeight);
            analysisScrollPane.setVbarPolicy(oldVbarPolicy);
            analysisScrollPane.setVvalue(oldVvalue);

            analysisRoot.setMinHeight(oldRootMinHeight);
            analysisRoot.setPrefHeight(oldRootPrefHeight);
            analysisRoot.setMaxHeight(oldRootMaxHeight);

            analysisRoot.requestLayout();

            if (analysisRoot.getParent() != null) {
                analysisRoot.getParent().requestLayout();
            }
        }
    }

    /*
     * ==========================================================
     * SENDING REPORTS
     * ==========================================================
     */

    @FXML
    private void sendAllReport(ActionEvent event) {
        sentItems.getChildren().clear();
        listOfGenerated.setContent(sentItems);

        generation.progressProperty().unbind();
        generation.setProgress(0);

        Button button = (Button) event.getSource();
        button.setDisable(true);

        dialogWhileGeneration("Report Sending Progress", "Sending reports");

        File reportFolder = new File(REPORT_DIRECTORY);

        CompletableFuture.runAsync(() -> {
            int total = data.size();
            int current = 0;

            for (Map.Entry<String, Student> entry : data.entrySet()) {

                String roll = entry.getKey();
                Student student = entry.getValue();

                try {
                    String telegramId = student.telegram_id();

                    if (telegramId != null && !telegramId.isBlank()) {

                        File pdf = new File(reportFolder, safeFileName(roll) + "_report.pdf");

                        if (pdf.exists() && pdf.isFile()) {
                            mainController.messageSender.sendDocument(pdf, Long.parseLong(telegramId.trim()), "Progress report");
                            addSendingStatus("✅ Sent: " + student.name() + " (" + roll + ")");
                        } else {
                            addSendingStatus("❌ PDF not found: " + student.name() + " (" + roll + ")");
                        }

                    } else {
                        addSendingStatus("⚠ No Telegram ID: " + student.name() + " (" + roll + ")");
                    }

                    Thread.sleep(1000);

                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    addSendingStatus("⚠ Sending interrupted.");
                    break;

                } catch (Exception exception) {
                    addSendingStatus("❌ Failed: " + student.name() + " (" + roll + ") - " + exception.getMessage());
                    exception.printStackTrace();
                }

                current++;

                double progress = total == 0 ? 1 : (double) current / total;

                Platform.runLater(() -> generation.setProgress(progress));
            }

        }).whenComplete((result, exception) ->
                Platform.runLater(() -> {
                    button.setDisable(false);
                    generation.setProgress(1);

                    if (exception != null) {
                        exception.printStackTrace();
                        showError("Report Sending Failed", getThrowableMessage(exception));
                        return;
                    }

                    showAlert(Alert.AlertType.INFORMATION, "Sending Completed", "All available reports have been processed.");
                })
        );
    }

    private void addSendingStatus(String message) {
        Platform.runLater(() -> sentItems.getChildren().add(new Label(message)));
    }

    /*
     * ==========================================================
     * DIALOGS AND GENERAL HELPERS
     * ==========================================================
     */

    public void dialogWhileGeneration(String title, String message) {
        DialogPane dialogPane = new DialogPane();

        DialogPane.Dialog<ButtonType> dialog = new DialogPane.Dialog<>(dialogPane, DialogPane.Type.WARNING);

        dialog.setTitle(title);
        dialog.setContentAlignment(Pos.CENTER);

        dialogContent.setSpacing(10);

        generation.setMaxWidth(Double.MAX_VALUE);
        generation.setMinHeight(10);

        VBox.setVgrow(listOfGenerated, Priority.ALWAYS);

        dialogContent.getChildren().setAll(new Label(message), generation, listOfGenerated);

        dialogContent.setPrefSize(700, 600);
        dialogContent.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        dialog.setContent(dialogContent);

        mainController.stackPane.getChildren().add(dialogPane);

        dialog.show();
    }

    private void showError(String title, String message) {
        showAlert(Alert.AlertType.ERROR, title, message);
    }

    private void showAlert(Alert.AlertType alertType, String title, String message) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> showAlert(alertType, title, message));
            return;
        }

        Alert alert = new Alert(alertType);
        alert.setTitle(title);
        alert.setHeaderText(null);

        alert.setContentText(message == null || message.isBlank() ? "No additional information is available." : message);

        if (report != null && report.getScene() != null && report.getScene().getWindow() != null) {
            alert.initOwner(report.getScene().getWindow());
        }

        alert.showAndWait();
    }

    private void requireFxThread() {
        if (!Platform.isFxApplicationThread()) {
            throw new IllegalStateException("This operation must run on the JavaFX Application Thread.");
        }
    }

    private void ensureParentDirectory(String outputFile) throws IOException {
        File file = new File(outputFile);
        File parent = file.getParentFile();

        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create directory: " + parent.getAbsolutePath());
        }
    }

    private String safeFileName(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private String getThrowableMessage(Throwable throwable) {
        if (throwable == null) {
            return "An unknown error occurred.";
        }

        Throwable current = throwable;

        while (current.getCause() != null) {
            current = current.getCause();
        }

        if (current.getMessage() == null || current.getMessage().isBlank()) {
            return current.getClass().getSimpleName();
        }

        return current.getMessage();
    }

    /*
     * ==========================================================
     * RECORDS
     * ==========================================================
     */

    public record SubjectScoreSummary(String subject, int examCount, int totalObtained, int totalPossible,
                                      double averageMarks, double percentage) {
    }

    public record GradeResult(String grade, String remark, String teacherRemark) {
    }

    public record StudentRank(int rank, String edNo, String name, String studentClass, int examsCount,
                              int totalObtained, int totalPossible, double percentage, String grade,
                              String teacherRemark) {
    }
}