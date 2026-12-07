package org.graded_classes.graded_attendance.controller.home;

import javafx.beans.property.ReadOnlyLongWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.input.MouseButton;

import java.net.URL;
import java.sql.*;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

public class SeatingPlanEditController implements Initializable {

    @FXML private ComboBox<String> dayComboBox;
    @FXML private TableView<SlotEntry> timetableTable;
    @FXML private TableColumn<SlotEntry, Number> serialColumn;
    @FXML private TableColumn<SlotEntry, String> timeColumn;
    @FXML private TableColumn<SlotEntry, String> roomColumn;
    @FXML private TableColumn<SlotEntry, String> subjectColumn;
    @FXML private TableColumn<SlotEntry, String> classColumn;
    @FXML private TableColumn<SlotEntry, String> teacherColumn;
    @FXML private TextField timeField;
    @FXML private TextField roomField;
    @FXML private TextField subjectField;
    @FXML private TextField classField;
    @FXML private TextField teacherField;
    @FXML private Button saveButton;
    @FXML private Button deleteButton;
    @FXML private Label statusLabel;

    private final ObservableList<SlotEntry> timetableEntries = FXCollections.observableArrayList();

    private final Map<String, String> dayTables = new LinkedHashMap<>(Map.of(
            "Monday", "SLOT_MON",
            "Tuesday", "SLOT_TUE",
            "Wednesday", "SLOT_WED",
            "Thursday", "SLOT_THU",
            "Friday", "SLOT_FRI",
            "Saturday", "SLOT_SAT",
            "Sunday", "SLOT_SUN"
    ));

    private Connection connection;
    private SlotEntry selectedEntry;

    public SeatingPlanEditController(Connection connection) {
        this.connection = connection;
    }

    public void setConnection(Connection connection) {
        this.connection = connection;
        if (dayComboBox != null && dayComboBox.getValue() != null) {
            loadTimetable();
        }
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        configureTable();
        configureDaySelector();
        configureSelection();
        updateButtonState();
    }

    private void configureTable() {
        timetableTable.setItems(timetableEntries);
        timetableTable.setPlaceholder(new Label("No timetable entries found for this day."));

        serialColumn.setCellValueFactory(data -> new ReadOnlyLongWrapper(timetableTable.getItems().indexOf(data.getValue()) + 1));
        timeColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().time()));
        roomColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().roomNo()));
        subjectColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().subject()));
        classColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().className()));
        teacherColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().teacher()));

        timeColumn.setComparator(this::compareTimes);
    }

    private void configureDaySelector() {
        dayComboBox.setItems(FXCollections.observableArrayList(
                "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
        ));

        dayComboBox.getSelectionModel().selectFirst();
        dayComboBox.valueProperty().addListener((observable, oldValue, newValue) -> {
            clearForm();
            loadTimetable();
        });

        if (connection != null) {
            loadTimetable();
        }
    }

    private void configureSelection() {
        timetableTable.getSelectionModel().selectedItemProperty().addListener((observable, oldValue, newValue) -> {
            selectedEntry = newValue;

            if (newValue != null) {
                timeField.setText(newValue.time());
                roomField.setText(newValue.roomNo());
                subjectField.setText(newValue.subject());
                classField.setText(newValue.className());
                teacherField.setText(newValue.teacher());
            }

            updateButtonState();
        });

        timetableTable.setRowFactory(table -> {
            TableRow<SlotEntry> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2 && !row.isEmpty()) {
                    timeField.requestFocus();
                }
            });
            return row;
        });
    }

    @FXML
    private void saveEntry() {
        if (!validateForm()) {
            return;
        }

        if (!isConnectionAvailable()) {
            return;
        }

        if (selectedEntry == null) {
            insertEntry();
        } else {
            updateEntry();
        }
    }

    private void insertEntry() {
        String sql = "INSERT INTO " + getSelectedTable() + " (Time, Room_No, Subject, Class, Teacher) VALUES (?, ?, ?, ?, ?)";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setStatementValues(statement);
            statement.executeUpdate();
            showSuccess("Timetable entry added successfully.");
            clearForm();
            loadTimetable();
        } catch (SQLException exception) {
            showDatabaseError("Could not add the timetable entry.", exception);
        }
    }

    private void updateEntry() {
        String sql = "UPDATE " + getSelectedTable() + " SET Time = ?, Room_No = ?, Subject = ?, Class = ?, Teacher = ? WHERE rowid = ?";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setStatementValues(statement);
            statement.setLong(6, selectedEntry.rowId());

            int affectedRows = statement.executeUpdate();

            if (affectedRows == 0) {
                showError("The selected entry no longer exists.");
            } else {
                showSuccess("Timetable entry updated successfully.");
            }

            clearForm();
            loadTimetable();
        } catch (SQLException exception) {
            showDatabaseError("Could not update the timetable entry.", exception);
        }
    }

    @FXML
    private void deleteEntry() {
        if (selectedEntry == null) {
            showError("Select an entry to delete.");
            return;
        }

        if (!isConnectionAvailable()) {
            return;
        }

        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
        confirmation.setTitle("Delete timetable entry");
        confirmation.setHeaderText("Delete the selected timetable entry?");
        confirmation.setContentText(selectedEntry.time() + " | " + selectedEntry.className() + " | " + selectedEntry.subject());

        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }

        String sql = "DELETE FROM " + getSelectedTable() + " WHERE rowid = ?";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, selectedEntry.rowId());

            int affectedRows = statement.executeUpdate();

            if (affectedRows == 0) {
                showError("The selected entry no longer exists.");
            } else {
                showSuccess("Timetable entry deleted successfully.");
            }

            clearForm();
            loadTimetable();
        } catch (SQLException exception) {
            showDatabaseError("Could not delete the timetable entry.", exception);
        }
    }

    @FXML
    private void loadTimetable() {
        timetableEntries.clear();

        if (!isConnectionAvailable() || dayComboBox.getValue() == null) {
            return;
        }

        String sql = "SELECT rowid, Time, Room_No, Subject, Class, Teacher FROM " + getSelectedTable() + " ORDER BY Time, Room_No";

        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {

            while (resultSet.next()) {
                timetableEntries.add(new SlotEntry(
                        resultSet.getLong("rowid"),
                        getNullableText(resultSet, "Time"),
                        getNullableText(resultSet, "Room_No"),
                        getNullableText(resultSet, "Subject"),
                        getNullableText(resultSet, "Class"),
                        getNullableText(resultSet, "Teacher")
                ));
            }

            statusLabel.setText(timetableEntries.size() + " timetable entries loaded.");
            statusLabel.getStyleClass().setAll("status-label");
        } catch (SQLException exception) {
            showDatabaseError("Could not load the timetable.", exception);
        }
    }

    @FXML
    private void clearForm() {
        selectedEntry = null;
        timetableTable.getSelectionModel().clearSelection();
        timeField.clear();
        roomField.clear();
        subjectField.clear();
        classField.clear();
        teacherField.clear();
        saveButton.setText("Add entry");
        updateButtonState();
        timeField.requestFocus();
    }

    private void setStatementValues(PreparedStatement statement) throws SQLException {
        statement.setString(1, timeField.getText().strip());
        statement.setString(2, roomField.getText().strip());
        statement.setString(3, subjectField.getText().strip());
        statement.setString(4, classField.getText().strip());
        statement.setString(5, teacherField.getText().strip());
    }

    private boolean validateForm() {
        if (timeField.getText().isBlank()) {
            showError("Enter the class time.");
            timeField.requestFocus();
            return false;
        }

        if (roomField.getText().isBlank()) {
            showError("Enter the room number.");
            roomField.requestFocus();
            return false;
        }

        if (subjectField.getText().isBlank()) {
            showError("Enter the subject.");
            subjectField.requestFocus();
            return false;
        }

        if (classField.getText().isBlank()) {
            showError("Enter the class.");
            classField.requestFocus();
            return false;
        }

        if (teacherField.getText().isBlank()) {
            showError("Enter the teacher.");
            teacherField.requestFocus();
            return false;
        }

        return true;
    }

    private boolean isConnectionAvailable() {
        try {
            if (connection == null || connection.isClosed()) {
                showError("The database connection is not available.");
                return false;
            }

            return true;
        } catch (SQLException exception) {
            showDatabaseError("Could not check the database connection.", exception);
            return false;
        }
    }

    private String getSelectedTable() {
        String table = dayTables.get(dayComboBox.getValue());

        if (table == null) {
            throw new IllegalStateException("No timetable table is configured for " + dayComboBox.getValue());
        }

        return table;
    }

    private String getNullableText(ResultSet resultSet, String column) throws SQLException {
        String value = resultSet.getString(column);
        return value == null ? "" : value;
    }

    private int compareTimes(String first, String second) {
        return Integer.compare(convertTimeToMinutes(first), convertTimeToMinutes(second));
    }

    private int convertTimeToMinutes(String value) {
        if (value == null || value.isBlank()) {
            return Integer.MAX_VALUE;
        }

        try {
            String normalized = value.strip().toUpperCase(Locale.ROOT);
            String[] timeAndPeriod = normalized.split("\\s+");
            String[] hourAndMinute = timeAndPeriod[0].split(":");

            int hour = Integer.parseInt(hourAndMinute[0]);
            int minute = hourAndMinute.length > 1 ? Integer.parseInt(hourAndMinute[1]) : 0;

            if (timeAndPeriod.length > 1) {
                if ("PM".equals(timeAndPeriod[1]) && hour != 12) {
                    hour += 12;
                } else if ("AM".equals(timeAndPeriod[1]) && hour == 12) {
                    hour = 0;
                }
            }

            return hour * 60 + minute;
        } catch (RuntimeException exception) {
            return Integer.MAX_VALUE;
        }
    }

    private void updateButtonState() {
        boolean editing = selectedEntry != null;
        saveButton.setText(editing ? "Update entry" : "Add entry");
        deleteButton.setDisable(!editing);
    }

    private void showSuccess(String message) {
        statusLabel.setText(message);
        statusLabel.getStyleClass().setAll("status-label", "success");
    }

    private void showError(String message) {
        statusLabel.setText(message);
        statusLabel.getStyleClass().setAll("status-label", "error");
    }

    private void showDatabaseError(String message, SQLException exception) {
        showError(message + " " + exception.getMessage());
        exception.printStackTrace();
    }

    public record SlotEntry(long rowId, String time, String roomNo, String subject, String className, String teacher) {
    }
}