package com.recordsandtracking.ui;

import com.recordsandtracking.sync.SupabaseContext;
import com.recordsandtracking.sync.SupabaseRestClient;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Modality;
import javafx.stage.Window;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Logger;

public class SignUpDialog {
    private static final Logger LOGGER = Logger.getLogger(SignUpDialog.class.getName());

    public static void show(Window owner) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Create Account");
        DialogHelper.style(dialog);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.initOwner(owner);
        dialog.setResizable(false);

        ThemeManager tm = ThemeManager.getInstance();

        VBox form = new VBox(0);
        form.setPrefWidth(360);
        form.setStyle("-fx-background-color: " + tm.cardBg() + ";");
        form.setPadding(new Insets(32));

        Label title = new Label("Create Account");
        title.setFont(Font.font("System", FontWeight.BOLD, 22));
        title.setTextFill(Color.web(tm.sidebarText()));

        Label sub = new Label("Fill in your details. An admin will approve your account.");
        sub.setFont(Font.font("System", 12));
        sub.setTextFill(Color.web(tm.sidebarMuted()));
        sub.setWrapText(true);

        VBox heading = new VBox(4, title, sub);
        heading.setPadding(new Insets(0, 0, 24, 0));

        // Court dropdown
        ComboBox<CourtEntry> courtBox = new ComboBox<>();
        courtBox.setMaxWidth(Double.MAX_VALUE);
        courtBox.setPromptText("Select court...");
        loadCourts(courtBox);
        VBox courtGroup = group("Court", courtBox);

        // Full name
        TextField nameField = new TextField();
        nameField.setPromptText("e.g., Jane Doe");
        VBox nameGroup = group("Full name", nameField);

        // Phone
        TextField phoneField = new TextField();
        phoneField.setPromptText("e.g., 0712345678");
        VBox phoneGroup = group("Phone number", phoneField);

        // Password with show/hide toggle
        PasswordField passField = new PasswordField();
        passField.setPromptText("Choose a password");
        TextField passVisible = new TextField();
        passVisible.setPromptText("Choose a password");
        passVisible.setManaged(false);
        passVisible.setVisible(false);
        passVisible.textProperty().bindBidirectional(passField.textProperty());

        ToggleButton passEye = eyeToggle();
        passEye.selectedProperty().addListener((obs, o, shown) -> {
            passField.setVisible(!shown);
            passField.setManaged(!shown);
            passVisible.setVisible(shown);
            passVisible.setManaged(shown);
        });

        StackPane passStack = new StackPane(passField, passVisible, passEye);
        StackPane.setAlignment(passEye, Pos.CENTER_RIGHT);
        passEye.setTranslateX(-4);

        // Strength bar
        HBox strengthBar = new HBox(4);
        Region s1 = strengthSegment(), s2 = strengthSegment(), s3 = strengthSegment(), s4 = strengthSegment();
        strengthBar.getChildren().addAll(s1, s2, s3, s4);
        Label strengthLabel = new Label("Password strength");
        strengthLabel.setFont(Font.font("System", 11));
        strengthLabel.setTextFill(Color.web(tm.sidebarMuted()));

        Label suggestionLabel = new Label();
        suggestionLabel.setFont(Font.font("System", 11));
        suggestionLabel.setTextFill(Color.web(tm.sidebarMuted()));
        suggestionLabel.setWrapText(true);
        suggestionLabel.setVisible(false);
        suggestionLabel.setManaged(false);

        passField.textProperty().addListener((obs, o, pwd) -> {
            int score = strengthScore(pwd);
            String[] colors = { tm.accentRed(), tm.accentOrange(), "#f59e0b", tm.accentGreen() };
            String[] labels = { "Too short", "Weak", "Fair", "Strong" };
            String fill = score == 0 ? tm.cardBorder() : colors[score - 1];
            s1.setStyle("-fx-background-color: " + (score >= 1 ? fill : tm.cardBorder()) + "; -fx-background-radius: 2;");
            s2.setStyle("-fx-background-color: " + (score >= 2 ? fill : tm.cardBorder()) + "; -fx-background-radius: 2;");
            s3.setStyle("-fx-background-color: " + (score >= 3 ? fill : tm.cardBorder()) + "; -fx-background-radius: 2;");
            s4.setStyle("-fx-background-color: " + (score >= 4 ? fill : tm.cardBorder()) + "; -fx-background-radius: 2;");
            strengthLabel.setText(pwd.isEmpty() ? "Password strength" : labels[Math.max(0, score - 1)]);
            strengthLabel.setTextFill(score == 0 ? Color.web(tm.sidebarMuted()) : Color.web(fill));

            String suggestion = passwordSuggestion(pwd);
            if (!pwd.isEmpty() && score < 4 && !suggestion.isEmpty()) {
                suggestionLabel.setText("💡 " + suggestion);
                suggestionLabel.setVisible(true);
                suggestionLabel.setManaged(true);
            } else {
                suggestionLabel.setVisible(false);
                suggestionLabel.setManaged(false);
            }
        });

        VBox passGroup = new VBox(0);
        Label passLbl = new Label("Password");
        passLbl.setFont(Font.font("System", FontWeight.BOLD, 12));
        passLbl.setTextFill(Color.web(tm.sidebarMuted()));
        passGroup.getChildren().addAll(passLbl, new Region() {{ setPrefHeight(5); }}, passStack,
                new Region() {{ setPrefHeight(6); }}, strengthBar,
                new Region() {{ setPrefHeight(4); }}, strengthLabel,
                new Region() {{ setPrefHeight(4); }}, suggestionLabel);
        passGroup.setPadding(new Insets(0, 0, 14, 0));

        // Confirm password with show/hide toggle
        PasswordField confirmField = new PasswordField();
        confirmField.setPromptText("Re-enter password");
        TextField confirmVisible = new TextField();
        confirmVisible.setPromptText("Re-enter password");
        confirmVisible.setManaged(false);
        confirmVisible.setVisible(false);
        confirmVisible.textProperty().bindBidirectional(confirmField.textProperty());

        ToggleButton confirmEye = eyeToggle();
        confirmEye.selectedProperty().addListener((obs, o, shown) -> {
            confirmField.setVisible(!shown);
            confirmField.setManaged(!shown);
            confirmVisible.setVisible(shown);
            confirmVisible.setManaged(shown);
        });

        StackPane confirmStack = new StackPane(confirmField, confirmVisible, confirmEye);
        StackPane.setAlignment(confirmEye, Pos.CENTER_RIGHT);
        confirmEye.setTranslateX(-4);

        Label matchLabel = new Label();
        matchLabel.setFont(Font.font("System", 11));
        matchLabel.setVisible(false);
        matchLabel.setManaged(false);

        javafx.beans.value.ChangeListener<String> matchListener = (obs, o, v) -> {
            String pass = passField.getText();
            String conf = confirmField.getText();
            if (conf.isEmpty()) {
                matchLabel.setVisible(false);
                matchLabel.setManaged(false);
            } else if (pass.equals(conf)) {
                matchLabel.setText("✓ Passwords match");
                matchLabel.setTextFill(Color.web(tm.accentGreen()));
                matchLabel.setVisible(true);
                matchLabel.setManaged(true);
            } else {
                matchLabel.setText("✗ Passwords do not match");
                matchLabel.setTextFill(Color.web(tm.accentRed()));
                matchLabel.setVisible(true);
                matchLabel.setManaged(true);
            }
        };
        confirmField.textProperty().addListener(matchListener);
        passField.textProperty().addListener(matchListener);

        Label confirmLbl = new Label("Confirm password");
        confirmLbl.setFont(Font.font("System", FontWeight.BOLD, 12));
        confirmLbl.setTextFill(Color.web(tm.sidebarMuted()));
        VBox confirmGroup = new VBox(0);
        confirmGroup.getChildren().addAll(confirmLbl, new Region() {{ setPrefHeight(5); }},
                confirmStack, new Region() {{ setPrefHeight(4); }}, matchLabel);
        confirmGroup.setPadding(new Insets(0, 0, 14, 0));

        Label errorLabel = new Label();
        errorLabel.setTextFill(Color.web(tm.accentRed()));
        errorLabel.setFont(Font.font("System", 12));
        errorLabel.setWrapText(true);
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);

        Button submitBtn = new Button("Request Account");
        submitBtn.setMaxWidth(Double.MAX_VALUE);
        submitBtn.getStyleClass().add("accent");
        submitBtn.setPrefHeight(44);
        submitBtn.setFont(Font.font("System", FontWeight.BOLD, 14));

        form.getChildren().addAll(heading, courtGroup, nameGroup, phoneGroup, passGroup, confirmGroup,
                errorLabel, new Region() {{ setPrefHeight(8); }}, submitBtn);

        submitBtn.setOnAction(e -> {
            CourtEntry court = courtBox.getValue();
            String name = nameField.getText().trim();
            String phone = phoneField.getText().trim();
            String pass = passField.getText();
            String confirm = confirmField.getText();

            if (court == null || name.isEmpty() || phone.isEmpty() || pass.isEmpty()) {
                showError(errorLabel, "Please fill in all fields.");
                return;
            }
            if (!pass.equals(confirm)) {
                showError(errorLabel, "Passwords do not match.");
                return;
            }
            if (pass.length() < 6) {
                showError(errorLabel, "Password must be at least 6 characters.");
                return;
            }

            submitBtn.setDisable(true);
            submitBtn.setText("Submitting...");

            new Thread(() -> {
                try {
                    SupabaseRestClient.getInstance().ensureAuthenticated();

                    String normalizedPhone = normalizePhone(phone);
                    var existing = SupabaseContext.getUserByPhone(court.id(), normalizedPhone);
                    if (existing.isPresent()) {
                        Platform.runLater(() -> {
                            showError(errorLabel, "A user with this phone number already exists for this court.");
                            submitBtn.setDisable(false);
                            submitBtn.setText("Request Account");
                        });
                        return;
                    }

                    String salt = com.recordsandtracking.util.SecurityUtil.generateSalt();
                    String hash = com.recordsandtracking.util.SecurityUtil.hashPassword(pass, salt);

                    Map<String, Object> data = new LinkedHashMap<>();
                    data.put("user_id", java.util.UUID.randomUUID().toString());
                    data.put("full_name", name);
                    data.put("email", normalizedPhone.replaceAll("[^a-zA-Z0-9]", "") + "@recordsandtracking.com");
                    data.put("phone_number", normalizedPhone);
                    data.put("court_id", court.id());
                    data.put("role", "CLERK");
                    data.put("status", "PENDING");
                    data.put("password_hash", hash);
                    data.put("salt", salt);
                    data.put("updated_at", java.time.Instant.now().toString());

                    SupabaseRestClient.getInstance().upsert("records_and_tracking_app_user", data);

                    Platform.runLater(() -> {
                        dialog.close();
                        Alert alert = new Alert(Alert.AlertType.INFORMATION,
                                "Your account request has been submitted.\nAn admin will review and activate your account.",
                                ButtonType.OK);
                        alert.setTitle("Registration Submitted");
                        alert.setHeaderText(null);
                        alert.showAndWait();
                    });
                } catch (Exception ex) {
                    LOGGER.warning("Sign-up failed: " + ex.getMessage());
                    Platform.runLater(() -> {
                        showError(errorLabel, "Registration failed. Check your connection and try again.");
                        submitBtn.setDisable(false);
                        submitBtn.setText("Request Account");
                    });
                }
            }, "signup-thread").start();
        });

        DialogPane pane = dialog.getDialogPane();
        pane.setContent(form);
        pane.getButtonTypes().add(ButtonType.CANCEL);
        Button cancelBtn = (Button) pane.lookupButton(ButtonType.CANCEL);
        cancelBtn.setVisible(false);
        cancelBtn.setManaged(false);

        dialog.showAndWait();
    }

    private static void showError(Label label, String msg) {
        label.setText(msg);
        label.setVisible(true);
        label.setManaged(true);
    }

    private static VBox group(String labelText, Control field) {
        Label lbl = new Label(labelText);
        lbl.setFont(Font.font("System", FontWeight.BOLD, 12));
        lbl.setTextFill(Color.web(ThemeManager.getInstance().sidebarMuted()));
        VBox g = new VBox(5, lbl, field);
        g.setPadding(new Insets(0, 0, 14, 0));
        return g;
    }

    private static VBox group(String labelText, StackPane stack) {
        Label lbl = new Label(labelText);
        lbl.setFont(Font.font("System", FontWeight.BOLD, 12));
        lbl.setTextFill(Color.web(ThemeManager.getInstance().sidebarMuted()));
        VBox g = new VBox(5, lbl, stack);
        g.setPadding(new Insets(0, 0, 14, 0));
        return g;
    }

    private static ToggleButton eyeToggle() {
        ToggleButton btn = new ToggleButton();
        btn.setText("👁");
        btn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-font-size: 13;");
        btn.setPadding(new Insets(0, 6, 0, 6));
        return btn;
    }

    private static Region strengthSegment() {
        Region r = new Region();
        r.setPrefHeight(4);
        r.setMaxHeight(4);
        HBox.setHgrow(r, Priority.ALWAYS);
        r.setStyle("-fx-background-color: " + ThemeManager.getInstance().cardBorder() + "; -fx-background-radius: 2;");
        return r;
    }

    private static int strengthScore(String pwd) {
        if (pwd.length() < 6) return 0;
        int score = 1;
        if (pwd.length() >= 10) score++;
        if (pwd.matches(".*[A-Z].*") && pwd.matches(".*[a-z].*")) score++;
        if (pwd.matches(".*[0-9].*") && pwd.matches(".*[^a-zA-Z0-9].*")) score++;
        return score;
    }

    private static String passwordSuggestion(String pwd) {
        if (pwd.length() < 6) return "Use at least 6 characters.";
        if (pwd.length() < 10) return "Make it longer — try at least 10 characters.";
        if (!pwd.matches(".*[A-Z].*")) return "Add an uppercase letter (e.g. A, B, C).";
        if (!pwd.matches(".*[a-z].*")) return "Add a lowercase letter (e.g. a, b, c).";
        if (!pwd.matches(".*[0-9].*")) return "Add a number (e.g. 1, 2, 3).";
        if (!pwd.matches(".*[^a-zA-Z0-9].*")) return "Add a special character (e.g. !, @, #).";
        return "";
    }

    private static void loadCourts(ComboBox<CourtEntry> box) {
        try (Connection conn = com.recordsandtracking.db.DatabaseManager.getInstance().getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT court_id, name FROM court WHERE name IS NOT NULL AND name <> court_id ORDER BY name")) {
            while (rs.next()) {
                box.getItems().add(new CourtEntry(rs.getString("name"), rs.getString("court_id")));
            }
        } catch (Exception e) {
            LOGGER.warning("Could not load courts: " + e.getMessage());
        }
        if (!box.getItems().isEmpty()) {
            box.getSelectionModel().selectFirst();
        }
    }

    private static String normalizePhone(String phone) {
        String clean = phone.replaceAll("[\\s-]", "");
        if (clean.startsWith("+")) return clean;
        if (clean.startsWith("0") && clean.length() == 10) return "+254" + clean.substring(1);
        if (clean.length() == 9 && (clean.startsWith("7") || clean.startsWith("1"))) return "+254" + clean;
        return clean;
    }

    private record CourtEntry(String name, String id) {
        @Override public String toString() { return name; }
    }
}
