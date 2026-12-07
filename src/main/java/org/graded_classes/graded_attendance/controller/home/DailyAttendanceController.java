package org.graded_classes.graded_attendance.controller.home;

import atlantafx.base.theme.Styles;
import com.dlsc.gemsfx.SearchField;
import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.FileChooser;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Predicate;

public class DailyAttendanceController {

    /*
     * Replace this method with your existing database connection method.
     *
     * Example:
     * return DatabaseConnection.getConnection();
     */
    MainController mainController;

    public DailyAttendanceController(MainController mainController) {
        this.mainController = mainController;
    }

    private Connection getConnection() throws SQLException {
        return mainController.gradedDataLoader.databaseLoader.getConnection();
    }

    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private static final DateTimeFormatter HEADER_DATE = DateTimeFormatter.ofPattern("EEEE, dd MMMM yyyy");

    @FXML
    private Label currentDateLabel;

    @FXML
    private ComboBox<String> classComboBox;

    @FXML
    private ComboBox<String> boardComboBox;

    @FXML
    private DatePicker fromDatePicker;

    @FXML
    private DatePicker toDatePicker;

    @FXML
    private SearchField<String> studentSearchField;

    @FXML
    private ComboBox<String> statusComboBox;

    @FXML
    private Button loadButton;

    @FXML
    private TableView<AttendanceRow> attendanceTable;

    @FXML
    private TableColumn<AttendanceRow, Number> serialColumn;

    @FXML
    private TableColumn<AttendanceRow, String> edNoColumn;

    @FXML
    private TableColumn<AttendanceRow, String> studentNameColumn;

    @FXML
    private TableColumn<AttendanceRow, String> classColumn;

    @FXML
    private TableColumn<AttendanceRow, String> boardColumn;

    @FXML
    private TableColumn<AttendanceRow, String> dateColumn;

    @FXML
    private TableColumn<AttendanceRow, Number> presentDaysColumn;

    @FXML
    private TableColumn<AttendanceRow, Number> absentDaysColumn;

    @FXML
    private TableColumn<AttendanceRow, Number> notRecordedDaysColumn;

    @FXML
    private TableColumn<AttendanceRow, Number> percentageColumn;

    @FXML
    private TableColumn<AttendanceRow, String> statusColumn;

    @FXML
    private Label totalStudentsLabel;

    @FXML
    private Label presentLabel;

    @FXML
    private Label absentLabel;

    @FXML
    private Label notRecordedLabel;

    @FXML
    private Label attendanceRateLabel;

    @FXML
    private Label presentDescriptionLabel;

    @FXML
    private Label absentDescriptionLabel;

    @FXML
    private Label resultInfoLabel;

    @FXML
    private Label resultCountLabel;

    @FXML
    private Label databaseStatusLabel;

    private final ObservableList<AttendanceRow> masterData = FXCollections.observableArrayList();

    private FilteredList<AttendanceRow> filteredData;

    @FXML
    private void initialize() {
        configureInitialValues();
        configureTable();
        configureSearch();
        configureStatusFilter();
        configureDateValidation();
        loadClassesAndBoards();
    }

    private void configureInitialValues() {
        LocalDate today = LocalDate.now();

        currentDateLabel.setText(today.format(HEADER_DATE));

        fromDatePicker.setValue(today);
        toDatePicker.setValue(today);

        statusComboBox.setItems(FXCollections.observableArrayList("All Status", "Present", "Absent", "Not Recorded", "Partially Present"));
        statusComboBox.getSelectionModel().selectFirst();

        boardComboBox.setItems(FXCollections.observableArrayList("All Boards", "CBSE", "ICSE"));
        boardComboBox.getSelectionModel().selectFirst();

        loadButton.getStyleClass().add(Styles.ACCENT);
    }

    private void configureTable() {
        serialColumn.setCellValueFactory(cellData -> new ReadOnlyIntegerWrapper(attendanceTable.getItems().indexOf(cellData.getValue()) + 1));

        edNoColumn.setCellValueFactory(new PropertyValueFactory<>("edNo"));

        studentNameColumn.setCellValueFactory(new PropertyValueFactory<>("studentName"));

        classColumn.setCellValueFactory(new PropertyValueFactory<>("studentClass"));

        boardColumn.setCellValueFactory(new PropertyValueFactory<>("board"));

        dateColumn.setCellValueFactory(new PropertyValueFactory<>("dateRange"));

        presentDaysColumn.setCellValueFactory(new PropertyValueFactory<>("presentDays"));

        absentDaysColumn.setCellValueFactory(new PropertyValueFactory<>("absentDays"));

        notRecordedDaysColumn.setCellValueFactory(new PropertyValueFactory<>("notRecordedDays"));

        percentageColumn.setCellValueFactory(new PropertyValueFactory<>("attendancePercentage"));

        statusColumn.setCellValueFactory(new PropertyValueFactory<>("status"));

        percentageColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Number percentage, boolean empty) {
                super.updateItem(percentage, empty);

                getStyleClass().removeAll("percentage-high", "percentage-medium", "percentage-low");

                if (empty || percentage == null) {
                    setText(null);
                    return;
                }

                double value = percentage.doubleValue();
                setText(String.format("%.1f%%", value));

                if (value >= 75) {
                    getStyleClass().add("percentage-high");
                } else if (value >= 50) {
                    getStyleClass().add("percentage-medium");
                } else {
                    getStyleClass().add("percentage-low");
                }
            }
        });

        statusColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);

                getStyleClass().removeAll("status-present", "status-absent", "status-not-recorded", "status-partial");

                if (empty || status == null) {
                    setText(null);
                    return;
                }

                setText(status);

                switch (status) {
                    case "Present" -> getStyleClass().add("status-present");
                    case "Absent" -> getStyleClass().add("status-absent");
                    case "Partially Present" -> getStyleClass().add("status-partial");
                    default -> getStyleClass().add("status-not-recorded");
                }
            }
        });

        attendanceTable.setRowFactory(tableView -> new TableRow<>() {
            @Override
            protected void updateItem(AttendanceRow row, boolean empty) {
                super.updateItem(row, empty);

                getStyleClass().removeAll("present-row", "absent-row", "not-recorded-row", "partial-row");

                if (empty || row == null) {
                    return;
                }

                switch (row.getStatus()) {
                    case "Present" -> getStyleClass().add("present-row");
                    case "Absent" -> getStyleClass().add("absent-row");
                    case "Partially Present" -> getStyleClass().add("partial-row");
                    default -> getStyleClass().add("not-recorded-row");
                }
            }
        });

        filteredData = new FilteredList<>(masterData, row -> true);
        attendanceTable.setItems(filteredData);
    }

    private void configureSearch() {
        studentSearchField.textProperty().addListener((observable, oldValue, newValue) -> applyFilters());
    }

    private void configureStatusFilter() {
        statusComboBox.valueProperty().addListener((observable, oldValue, newValue) -> applyFilters());
    }

    private void configureDateValidation() {
        fromDatePicker.valueProperty().addListener((observable, oldDate, newDate) -> {
            if (newDate != null && toDatePicker.getValue() != null && newDate.isAfter(toDatePicker.getValue())) {
                toDatePicker.setValue(newDate);
            }
        });

        toDatePicker.valueProperty().addListener((observable, oldDate, newDate) -> {
            if (newDate != null && fromDatePicker.getValue() != null && newDate.isBefore(fromDatePicker.getValue())) {
                fromDatePicker.setValue(newDate);
            }
        });
    }

    private void loadClassesAndBoards() {
        Task<FilterData> task = new Task<>() {
            @Override
            protected FilterData call() throws Exception {
                Set<String> classes = new TreeSet<>(new ClassNameComparator());
                Set<String> boards = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

                String sql = """
                        SELECT DISTINCT class, board
                        FROM StudentData
                        WHERE class IS NOT NULL
                          AND TRIM(class) <> ''
                        ORDER BY class
                        """;

                try{
                    Connection connection = getConnection(); PreparedStatement statement = connection.prepareStatement(sql); ResultSet resultSet = statement.executeQuery() ;

                    while (resultSet.next()) {
                        String className = normalize(resultSet.getString("class"));

                        String board = normalize(resultSet.getString("board"));

                        if (!className.isBlank()) {
                            classes.add(className);
                        }

                        if (!board.isBlank()) {
                            boards.add(board);
                        }
                    }
                } catch (SQLException e) {
                    throw new RuntimeException(e);
                }

                return new FilterData(new ArrayList<>(classes), new ArrayList<>(boards));
            }
        };

        task.setOnSucceeded(event -> {
            FilterData filterData = task.getValue();

            classComboBox.setItems(FXCollections.observableArrayList(filterData.classes()));

            ObservableList<String> boardItems = FXCollections.observableArrayList("All Boards");

            boardItems.addAll(filterData.boards());
            boardComboBox.setItems(boardItems);
            boardComboBox.getSelectionModel().selectFirst();

            databaseStatusLabel.setText("Ready");
        });

        task.setOnFailed(event -> {
            databaseStatusLabel.setText("Could not load filters");
            showError("Database Error", getExceptionMessage(task.getException()));
        });

        Thread thread = new Thread(task, "daily-attendance-filter-loader");
        thread.setDaemon(true);
        thread.start();
    }

    @FXML
    private void handleLoadAttendance() {
        String selectedClass = classComboBox.getValue();
        LocalDate fromDate = fromDatePicker.getValue();
        LocalDate toDate = toDatePicker.getValue();

        if (selectedClass == null || selectedClass.isBlank()) {
            showWarning("Class Required", "Please select a class before loading attendance.");
            return;
        }

        if (fromDate == null || toDate == null) {
            showWarning("Date Required", "Please select both the starting and ending dates.");
            return;
        }

        if (fromDate.isAfter(toDate)) {
            showWarning("Invalid Date Range", "The starting date cannot be after the ending date.");
            return;
        }

        loadAttendanceAsync(selectedClass, boardComboBox.getValue(), fromDate, toDate);
    }

    private void loadAttendanceAsync(String selectedClass, String selectedBoard, LocalDate fromDate, LocalDate toDate) {
        setLoading(true);

        Task<List<AttendanceRow>> task = new Task<>() {
            @Override
            protected List<AttendanceRow> call() throws Exception {
                return findAttendance(selectedClass, selectedBoard, fromDate, toDate);
            }
        };

        task.setOnSucceeded(event -> {
            masterData.setAll(task.getValue());

            studentSearchField.clear();
            statusComboBox.getSelectionModel().selectFirst();

            applyFilters();
            updateSummary();

            String formattedRange = formatDateRange(fromDate, toDate);

            resultInfoLabel.setText(selectedClass + " attendance for " + formattedRange);

            databaseStatusLabel.setText("Updated " + java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("hh:mm a")));

            setLoading(false);
        });

        task.setOnFailed(event -> {
            setLoading(false);

            databaseStatusLabel.setText("Unable to load attendance");

            showError("Attendance Loading Failed", getExceptionMessage(task.getException()));
        });

        Thread thread = new Thread(task, "daily-attendance-loader");
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Present rule: A student is present when check_in is not null or blank.
     * Absent rule: An Attendance row exists for the student and date, but check_in is null or blank.
     * Not Recorded rule: No Attendance row exists for that student and date.
     */
    private List<AttendanceRow> findAttendance(
            String selectedClass,
            String selectedBoard,
            LocalDate fromDate,
            LocalDate toDate
    ) throws SQLException {

        if (selectedClass == null || selectedClass.isBlank()) {
            throw new IllegalArgumentException("Please select a class.");
        }

        if (fromDate == null || toDate == null) {
            throw new IllegalArgumentException("Please select both dates.");
        }

        if (fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException("From date cannot be after to date.");
        }

        boolean allBoards = selectedBoard == null
                || selectedBoard.isBlank()
                || selectedBoard.equalsIgnoreCase("All Boards");

        String boardCondition = allBoards
                ? ""
                : " AND UPPER(TRIM(COALESCE(s.board, ''))) = UPPER(TRIM(?)) ";

        String sql = """
            WITH DailyAttendance AS (
                SELECT
                    ed_no,
                    DATE(date) AS attendance_date,
                    MAX(
                        CASE
                            WHEN check_in IS NOT NULL
                            AND TRIM(check_in) <> ''
                            THEN 1
                            ELSE 0
                        END
                    ) AS present
                FROM Attendance
                WHERE DATE(date) BETWEEN DATE(?) AND DATE(?)
                GROUP BY ed_no, DATE(date)
            )
            SELECT
                s.ed_no,
                s.name AS student_name,
                s.class AS student_class,
                COALESCE(s.board, '') AS board,

                COALESCE(SUM(
                    CASE
                        WHEN a.present = 1 THEN 1
                        ELSE 0
                    END
                ), 0) AS present_days,

                COALESCE(SUM(
                    CASE
                        WHEN a.attendance_date = DATE(?)
                        AND a.present = 0
                        THEN 1
                        ELSE 0
                    END
                ), 0) AS current_day_absent,

                COALESCE(SUM(
                    CASE
                        WHEN a.attendance_date = DATE(?)
                        THEN 1
                        ELSE 0
                    END
                ), 0) AS current_day_recorded

            FROM StudentData s

            LEFT JOIN DailyAttendance a
                ON a.ed_no = s.ed_no

            WHERE TRIM(s.class) = TRIM(?)
            """
                + boardCondition
                + """
            GROUP BY
                s.ed_no,
                s.name,
                s.class,
                s.board

            ORDER BY
                s.name COLLATE NOCASE
            """;

        LocalDate today = LocalDate.now();

        long totalCalendarDays = ChronoUnit.DAYS.between(fromDate, toDate) + 1;

        LocalDate attendanceQueryEnd = toDate.isAfter(today) ? today : toDate;

        long completedPastDays = 0;

        LocalDate pastEnd = toDate.isBefore(today) ? toDate : today.minusDays(1);

        if (!fromDate.isAfter(pastEnd)) {
            completedPastDays = ChronoUnit.DAYS.between(fromDate, pastEnd) + 1;
        }

        boolean currentDateIncluded = !today.isBefore(fromDate) && !today.isAfter(toDate);

        List<AttendanceRow> result = new ArrayList<>();

        try {
            Connection connection = getConnection();

            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                int parameterIndex = 1;

                statement.setString(parameterIndex++, fromDate.toString());
                statement.setString(parameterIndex++, attendanceQueryEnd.toString());
                statement.setString(parameterIndex++, today.toString());
                statement.setString(parameterIndex++, today.toString());
                statement.setString(parameterIndex++, selectedClass.trim());

                if (!allBoards) {
                    statement.setString(parameterIndex, selectedBoard.trim());
                }

                try (ResultSet resultSet = statement.executeQuery()) {
                    while (resultSet.next()) {
                        int presentDays = resultSet.getInt("present_days");
                        int currentDayAbsent = resultSet.getInt("current_day_absent");
                        int currentDayRecorded = resultSet.getInt("current_day_recorded");

                        int currentDayPresent = currentDayRecorded > 0 && currentDayAbsent == 0 ? 1 : 0;
                        int pastPresentDays = Math.max(0, presentDays - currentDayPresent);

                        int absentDays = (int) Math.max(0, completedPastDays - pastPresentDays);

                        if (currentDateIncluded && currentDayRecorded > 0 && currentDayAbsent > 0) {
                            absentDays++;
                        }

                        int countedDays = presentDays + absentDays;
                        int notRecordedDays = (int) Math.max(0, totalCalendarDays - countedDays);

                        double percentage = countedDays == 0
                                ? 0.0
                                : presentDays * 100.0 / countedDays;

                        String status = determineStatus(
                                presentDays,
                                absentDays,
                                notRecordedDays,
                                totalCalendarDays
                        );

                        result.add(new AttendanceRow(
                                normalize(resultSet.getString("ed_no")),
                                normalize(resultSet.getString("student_name")),
                                normalize(resultSet.getString("student_class")),
                                normalize(resultSet.getString("board")),
                                formatDateRange(fromDate, toDate),
                                presentDays,
                                absentDays,
                                notRecordedDays,
                                percentage,
                                status
                        ));
                    }
                }
            }
        } catch (SQLException exception) {
            throw new SQLException(
                    "Could not load attendance: " + exception.getMessage(),
                    exception
            );
        }

        return result;
    }
    private String determineStatus(int presentDays, int absentDays, int notRecordedDays, long totalDays) {
        if (notRecordedDays == totalDays) { return "Not Recorded"; }
        if (presentDays > 0 && absentDays == 0) { return "Present"; }
        if (absentDays > 0 && presentDays == 0) { return "Absent"; }
        if (presentDays > 0 && absentDays > 0) { return "Partially Present"; }
        return "Not Recorded";
    }

    private void applyFilters() {
        if (filteredData == null) { return; }

        String searchText = normalize(studentSearchField.getText()).toLowerCase(Locale.ROOT);

        String selectedStatus = statusComboBox.getValue();

        Predicate<AttendanceRow> predicate = row -> {
            boolean matchesSearch = searchText.isBlank() || row.getStudentName().toLowerCase(Locale.ROOT).contains(searchText) || row.getEdNo().toLowerCase(Locale.ROOT).contains(searchText);

            boolean matchesStatus = selectedStatus == null || selectedStatus.equals("All Status") || row.getStatus().equals(selectedStatus);

            return matchesSearch && matchesStatus;
        };

        filteredData.setPredicate(predicate);

        resultCountLabel.setText(filteredData.size() + (filteredData.size() == 1 ? " record" : " records"));

        attendanceTable.refresh();
    }

    private void updateSummary() {
        int totalStudents = masterData.size();

        int totalPresentEntries = masterData.stream().mapToInt(AttendanceRow::getPresentDays).sum();

        int totalAbsentEntries = masterData.stream().mapToInt(AttendanceRow::getAbsentDays).sum();

        int totalNotRecordedEntries = masterData.stream().mapToInt(AttendanceRow::getNotRecordedDays).sum();

        int recordedEntries = totalPresentEntries + totalAbsentEntries;

        double attendanceRate = recordedEntries == 0 ? 0 : totalPresentEntries * 100.0 / recordedEntries;

        long presentStudents = masterData.stream().filter(row -> row.getStatus().equals("Present")).count();

        long absentStudents = masterData.stream().filter(row -> row.getStatus().equals("Absent")).count();

        long notRecordedStudents = masterData.stream().filter(row -> row.getStatus().equals("Not Recorded")).count();

        boolean singleDay = Objects.equals(fromDatePicker.getValue(), toDatePicker.getValue());

        totalStudentsLabel.setText(String.valueOf(totalStudents));

        if (singleDay) {
            presentLabel.setText(String.valueOf(presentStudents));
            absentLabel.setText(String.valueOf(absentStudents));
            notRecordedLabel.setText(String.valueOf(notRecordedStudents));
        } else {
            presentLabel.setText(String.valueOf(totalPresentEntries));
            absentLabel.setText(String.valueOf(totalAbsentEntries));
            notRecordedLabel.setText(String.valueOf(totalNotRecordedEntries));
        }

        attendanceRateLabel.setText(String.format("%.1f%%", attendanceRate));

        presentDescriptionLabel.setText(totalPresentEntries + (totalPresentEntries == 1 ? " attendance entry" : " attendance entries"));

        absentDescriptionLabel.setText(totalAbsentEntries + (totalAbsentEntries == 1 ? " absence entry" : " absence entries"));
    }

    @FXML
    private void handleRefresh() {
        handleLoadAttendance();
    }

    @FXML
    private void handleClearFilters() {
        classComboBox.getSelectionModel().clearSelection();
        boardComboBox.getSelectionModel().selectFirst();

        LocalDate today = LocalDate.now();
        fromDatePicker.setValue(today);
        toDatePicker.setValue(today);

        studentSearchField.clear();
        statusComboBox.getSelectionModel().selectFirst();

        masterData.clear();

        resetSummary();

        resultInfoLabel.setText("Select a class and date to view attendance.");

        resultCountLabel.setText("0 records");
        databaseStatusLabel.setText("Ready");
    }

    private void resetSummary() {
        totalStudentsLabel.setText("0");
        presentLabel.setText("0");
        absentLabel.setText("0");
        notRecordedLabel.setText("0");
        attendanceRateLabel.setText("0%");

        presentDescriptionLabel.setText("0 attendance entries");
        absentDescriptionLabel.setText("0 absence entries");
    }

    @FXML
    private void handleExportCsv() {
        if (filteredData == null || filteredData.isEmpty()) {
            showWarning("Nothing to Export", "Load attendance records before exporting.");
            return;
        }

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Export Daily Attendance");

        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV File", "*.csv"));

        String className = safeFileName(classComboBox.getValue());

        String startDate = fromDatePicker.getValue() == null ? "attendance" : fromDatePicker.getValue().toString();

        fileChooser.setInitialFileName("Attendance_" + className + "_" + startDate + ".csv");

        File file = fileChooser.showSaveDialog(attendanceTable.getScene().getWindow());

        if (file == null) { return; }

        try (BufferedWriter writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
            writer.write("ED No.,Student Name,Class,Board,Date Range," + "Present,Absent,Not Recorded,Attendance %,Status");
            writer.newLine();

            for (AttendanceRow row : filteredData) {
                writer.write(String.join(
                        ",",
                        csv(row.getEdNo()),
                        csv(row.getStudentName()),
                        csv(row.getStudentClass()),
                        csv(row.getBoard()),
                        csv(row.getDateRange()),
                        String.valueOf(row.getPresentDays()),
                        String.valueOf(row.getAbsentDays()),
                        String.valueOf(row.getNotRecordedDays()),
                        String.format(Locale.US, "%.1f", row.getAttendancePercentage()),
                        csv(row.getStatus())
                ));
                writer.newLine();
            }

            showInformation("Export Complete", "Attendance was exported successfully to:\n" + file.getAbsolutePath());

        } catch (IOException exception) {
            showError("Export Failed", exception.getMessage());
        }
    }

    private void setLoading(boolean loading) {
        loadButton.setDisable(loading);
        classComboBox.setDisable(loading);
        boardComboBox.setDisable(loading);
        fromDatePicker.setDisable(loading);
        toDatePicker.setDisable(loading);

        if (loading) {
            loadButton.setText("Loading...");
            databaseStatusLabel.setText("Loading attendance...");
        } else {
            loadButton.setText("View Attendance");
        }
    }

    private String formatDateRange(LocalDate fromDate, LocalDate toDate) {
        if (fromDate.equals(toDate)) {
            return fromDate.format(DISPLAY_DATE);
        }

        return fromDate.format(DISPLAY_DATE) + " - " + toDate.format(DISPLAY_DATE);
    }

    private String csv(String value) {
        String safeValue = value == null ? "" : value;
        return "\"" + safeValue.replace("\"", "\"\"") + "\"";
    }

    private String safeFileName(String value) {
        if (value == null || value.isBlank()) { return "Selected_Class"; }

        return value.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private String getExceptionMessage(Throwable throwable) {
        if (throwable == null) { return "An unknown error occurred."; }

        Throwable cause = throwable;

        while (cause.getCause() != null) {
            cause = cause.getCause();
        }

        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }

    private void showWarning(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showInformation(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private record FilterData(List<String> classes, List<String> boards) {
    }

    private static final class ClassNameComparator implements Comparator<String> {

        @Override
        public int compare(String first, String second) {
            Integer firstNumber = extractNumber(first);
            Integer secondNumber = extractNumber(second);

            if (firstNumber != null && secondNumber != null) {
                int comparison = Integer.compare(firstNumber, secondNumber);

                if (comparison != 0) { return comparison; }
            }

            return first.compareToIgnoreCase(second);
        }

        private Integer extractNumber(String value) {
            if (value == null) { return null; }

            String digits = value.replaceAll("\\D+", "");

            if (digits.isBlank()) { return null; }

            try {
                return Integer.parseInt(digits);
            } catch (NumberFormatException exception) {
                return null;
            }
        }
    }

    public static final class AttendanceRow {

        private final StringProperty edNo = new SimpleStringProperty();

        private final StringProperty studentName = new SimpleStringProperty();

        private final StringProperty studentClass = new SimpleStringProperty();

        private final StringProperty board = new SimpleStringProperty();

        private final StringProperty dateRange = new SimpleStringProperty();

        private final IntegerProperty presentDays = new SimpleIntegerProperty();

        private final IntegerProperty absentDays = new SimpleIntegerProperty();

        private final IntegerProperty notRecordedDays = new SimpleIntegerProperty();

        private final DoubleProperty attendancePercentage = new SimpleDoubleProperty();

        private final StringProperty status = new SimpleStringProperty();

        public AttendanceRow(String edNo, String studentName, String studentClass, String board, String dateRange, int presentDays, int absentDays, int notRecordedDays, double attendancePercentage, String status) {
            this.edNo.set(edNo);
            this.studentName.set(studentName);
            this.studentClass.set(studentClass);
            this.board.set(board);
            this.dateRange.set(dateRange);
            this.presentDays.set(presentDays);
            this.absentDays.set(absentDays);
            this.notRecordedDays.set(notRecordedDays);
            this.attendancePercentage.set(attendancePercentage);
            this.status.set(status);
        }

        public String getEdNo() { return edNo.get(); }

        public StringProperty edNoProperty() { return edNo; }

        public String getStudentName() { return studentName.get(); }

        public StringProperty studentNameProperty() { return studentName; }

        public String getStudentClass() { return studentClass.get(); }

        public StringProperty studentClassProperty() { return studentClass; }

        public String getBoard() { return board.get(); }

        public StringProperty boardProperty() { return board; }

        public String getDateRange() { return dateRange.get(); }

        public StringProperty dateRangeProperty() { return dateRange; }

        public int getPresentDays() { return presentDays.get(); }

        public IntegerProperty presentDaysProperty() { return presentDays; }

        public int getAbsentDays() { return absentDays.get(); }

        public IntegerProperty absentDaysProperty() { return absentDays; }

        public int getNotRecordedDays() { return notRecordedDays.get(); }

        public IntegerProperty notRecordedDaysProperty() { return notRecordedDays; }

        public double getAttendancePercentage() { return attendancePercentage.get(); }

        public DoubleProperty attendancePercentageProperty() { return attendancePercentage; }

        public String getStatus() { return status.get(); }

        public StringProperty statusProperty() { return status; }
    }
}