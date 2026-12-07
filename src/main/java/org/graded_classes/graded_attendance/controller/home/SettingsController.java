package org.graded_classes.graded_attendance.controller.home;

import atlantafx.base.theme.NordDark;
import atlantafx.base.theme.NordLight;
import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.util.Duration;

import java.util.Objects;
import java.util.prefs.Preferences;

public class SettingsController {

    private static final String THEME_KEY = "application.theme";
    private static final String ACCENT_KEY = "application.accent";
    private static final String ANIMATIONS_KEY = "application.animations";

    private static final String PRIMER_LIGHT = "PRIMER_LIGHT";
    private static final String PRIMER_DARK = "PRIMER_DARK";
    private static final String NORD_LIGHT = "NORD_LIGHT";
    private static final String NORD_DARK = "NORD_DARK";

    private static final String DEFAULT_THEME = PRIMER_LIGHT;
    private static final String DEFAULT_ACCENT = "Blue";

    private final Preferences preferences =
            Preferences.userNodeForPackage(SettingsController.class);

    @FXML
    private ToggleButton primerLightButton;

    @FXML
    private ToggleButton primerDarkButton;

    @FXML
    private ToggleButton nordLightButton;

    @FXML
    private ToggleButton nordDarkButton;

    @FXML
    private ComboBox<String> accentColourComboBox;

    @FXML
    private CheckBox animationsCheckBox;

    @FXML
    private Label selectedThemeLabel;

    @FXML
    private Label statusLabel;

    @FXML
    private void initialize() {
        configureAccentColours();
        loadSavedSettings();
    }

    private void configureAccentColours() {
        accentColourComboBox.getItems().setAll(
                "Blue",
                "Green",
                "Purple",
                "Orange",
                "Red"
        );
    }

    private void loadSavedSettings() {
        String savedTheme = preferences.get(THEME_KEY, DEFAULT_THEME);
        String savedAccent = preferences.get(ACCENT_KEY, DEFAULT_ACCENT);
        boolean animationsEnabled =
                preferences.getBoolean(ANIMATIONS_KEY, true);

        accentColourComboBox.setValue(savedAccent);
        animationsCheckBox.setSelected(animationsEnabled);

        applyTheme(savedTheme, false);
        applyAccentColour(savedAccent);
    }

    @FXML
    private void applyPrimerLight() {
        applyTheme(PRIMER_LIGHT, true);
    }

    @FXML
    private void applyPrimerDark() {
        applyTheme(PRIMER_DARK, true);
    }

    @FXML
    private void applyNordLight() {
        applyTheme(NORD_LIGHT, true);
    }

    @FXML
    private void applyNordDark() {
        applyTheme(NORD_DARK, true);
    }

    private void applyTheme(String themeName, boolean showStatus) {
        switch (themeName) {
            case PRIMER_DARK -> {
                Application.setUserAgentStylesheet(
                        new PrimerDark().getUserAgentStylesheet()
                );

                primerDarkButton.setSelected(true);
                selectedThemeLabel.setText("Primer Dark");
            }

            case NORD_LIGHT -> {
                Application.setUserAgentStylesheet(
                        new NordLight().getUserAgentStylesheet()
                );

                nordLightButton.setSelected(true);
                selectedThemeLabel.setText("Nord Light");
            }

            case NORD_DARK -> {
                Application.setUserAgentStylesheet(
                        new NordDark().getUserAgentStylesheet()
                );

                nordDarkButton.setSelected(true);
                selectedThemeLabel.setText("Nord Dark");
            }

            default -> {
                themeName = PRIMER_LIGHT;

                Application.setUserAgentStylesheet(
                        new PrimerLight().getUserAgentStylesheet()
                );

                primerLightButton.setSelected(true);
                selectedThemeLabel.setText("Primer Light");
            }
        }

        preferences.put(THEME_KEY, themeName);

        if (showStatus) {
            showStatus("Theme changed successfully.");
        }
    }

    @FXML
    private void resetTheme() {
        applyTheme(DEFAULT_THEME, true);
    }

    @FXML
    private void changeAccentColour() {
        String accentColour = accentColourComboBox.getValue();

        if (accentColour == null) {
            return;
        }

        preferences.put(ACCENT_KEY, accentColour);
        applyAccentColour(accentColour);
        showStatus("Accent colour changed to " + accentColour + ".");
    }

    private void applyAccentColour(String accentColour) {
        String accentStylesheet = getAccentStylesheet(accentColour);

        removePreviousAccentStylesheets();

        if (accentStylesheet == null) {
            return;
        }

        Application.getUserAgentStylesheet();

        if (statusLabel.getScene() != null) {
            statusLabel.getScene().getStylesheets().add(accentStylesheet);
        }
    }

    private String getAccentStylesheet(String accentColour) {
        String resourcePath = switch (accentColour) {
            case "Green" -> "/org/graded_classes/graded_attendance/css/accent-green.css";
            case "Purple" -> "/org/graded_classes/graded_attendance/css/accent-purple.css";
            case "Orange" -> "/org/graded_classes/graded_attendance/css/accent-orange.css";
            case "Red" -> "/org/graded_classes/graded_attendance/css/accent-red.css";
            default -> null;
        };

        if (resourcePath == null) {
            return null;
        }

        return Objects.requireNonNull(
                getClass().getResource(resourcePath),
                "Missing accent stylesheet: " + resourcePath
        ).toExternalForm();
    }

    private void removePreviousAccentStylesheets() {
        if (statusLabel.getScene() == null) {
            return;
        }

        statusLabel.getScene().getStylesheets().removeIf(stylesheet ->
                stylesheet.contains("accent-green.css")
                        || stylesheet.contains("accent-purple.css")
                        || stylesheet.contains("accent-orange.css")
                        || stylesheet.contains("accent-red.css")
        );
    }

    @FXML
    private void saveAnimationPreference() {
        boolean enabled = animationsCheckBox.isSelected();

        preferences.putBoolean(ANIMATIONS_KEY, enabled);

        showStatus(
                enabled
                        ? "Interface animations enabled."
                        : "Interface animations disabled."
        );
    }

    @FXML
    private void restoreDefaults() {
        accentColourComboBox.setValue(DEFAULT_ACCENT);
        animationsCheckBox.setSelected(true);

        preferences.put(ACCENT_KEY, DEFAULT_ACCENT);
        preferences.putBoolean(ANIMATIONS_KEY, true);

        removePreviousAccentStylesheets();
        applyTheme(DEFAULT_THEME, false);

        showStatus("Default settings restored.");
    }

    private void showStatus(String message) {
        statusLabel.setText(message);

        PauseTransition clearMessage =
                new PauseTransition(Duration.seconds(3));

        clearMessage.setOnFinished(event -> statusLabel.setText(""));
        clearMessage.play();
    }

    public static void applySavedThemeOnStartup() {
        Preferences preferences =
                Preferences.userNodeForPackage(SettingsController.class);

        String savedTheme =
                preferences.get(THEME_KEY, DEFAULT_THEME);

        switch (savedTheme) {
            case PRIMER_DARK -> Application.setUserAgentStylesheet(
                    new PrimerDark().getUserAgentStylesheet()
            );

            case NORD_LIGHT -> Application.setUserAgentStylesheet(
                    new NordLight().getUserAgentStylesheet()
            );

            case NORD_DARK -> Application.setUserAgentStylesheet(
                    new NordDark().getUserAgentStylesheet()
            );

            default -> Application.setUserAgentStylesheet(
                    new PrimerLight().getUserAgentStylesheet()
            );
        }
    }

    public static boolean areAnimationsEnabled() {
        Preferences preferences =
                Preferences.userNodeForPackage(SettingsController.class);

        return preferences.getBoolean(ANIMATIONS_KEY, true);
    }
}