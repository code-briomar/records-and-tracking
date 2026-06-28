package com.recordsandtracking.ui;

import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinUser;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Factory for styled, undecorated modal dialogs that match the app theme.
 * Use {@link #show} to display a custom content pane as a modal.
 * Use {@link #stripTitleBar} to hide the OS chrome on a standard Dialog.
 */
public class DialogHelper {

    private static final ThemeManager tm = ThemeManager.getInstance();

    /**
     * Shows a custom undecorated modal with an internal header (title + subtitle + close button).
     * Returns the Stage so the caller can close it programmatically if needed.
     */
    public static Stage show(Window owner, String title, String subtitle, Parent content,
                             double prefWidth, double prefHeight) {
        boolean dark = tm.isDark();
        String bg      = dark ? "#1e1e1e" : "#ffffff";
        String border  = dark ? "#ffffff18" : "#00000018";
        String textClr = tm.sidebarText();
        String mutedClr = tm.sidebarMuted();

        // --- Header ---
        Label titleLbl = new Label(title);
        titleLbl.setFont(Font.font("Inter", FontWeight.BOLD, 16));
        titleLbl.setStyle("-fx-text-fill: " + textClr + ";");

        Label subtitleLbl = new Label(subtitle);
        subtitleLbl.setFont(Font.font("Inter", 12));
        subtitleLbl.setStyle("-fx-text-fill: " + mutedClr + ";");
        subtitleLbl.setVisible(subtitle != null && !subtitle.isBlank());
        subtitleLbl.setManaged(subtitle != null && !subtitle.isBlank());

        VBox titleBox = new VBox(2, titleLbl, subtitleLbl);

        FontIcon closeIco = new FontIcon(Feather.X);
        closeIco.setIconSize(14);
        closeIco.setIconColor(Color.web(mutedClr));
        Button closeBtn = new Button();
        closeBtn.setGraphic(closeIco);
        closeBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(titleBox, spacer, closeBtn);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(18, 18, 14, 22));
        header.setStyle(String.format(
            "-fx-border-color: transparent transparent %s transparent; -fx-border-width: 0 0 1 0;", border));

        // --- Footer ---
        Button footerClose = new Button("Close");
        footerClose.setFont(Font.font("Inter", FontWeight.NORMAL, 13));
        footerClose.setStyle(String.format(
            "-fx-background-color: transparent; -fx-text-fill: %s; -fx-border-color: %s;" +
            "-fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 7 20; -fx-cursor: hand;",
            textClr, border));

        HBox footer = new HBox(footerClose);
        footer.setAlignment(Pos.CENTER_RIGHT);
        footer.setPadding(new Insets(12, 18, 14, 18));
        footer.setStyle(String.format(
            "-fx-border-color: %s transparent transparent transparent; -fx-border-width: 1 0 0 0;", border));

        // --- Root layout ---
        VBox root = new VBox(header, content, footer);
        VBox.setVgrow(content, Priority.ALWAYS);
        root.setStyle(String.format(
            "-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 10;" +
            "-fx-background-radius: 10; -fx-effect: dropshadow(gaussian,rgba(0,0,0,0.45),30,0,0,6);",
            bg, border));

        // --- Stage ---
        Stage stage = new Stage(StageStyle.TRANSPARENT);
        stage.initModality(Modality.WINDOW_MODAL);
        if (owner != null) stage.initOwner(owner);

        Scene scene = new Scene(root, prefWidth, prefHeight);
        scene.setFill(Color.TRANSPARENT);

        // Load app stylesheets so theming applies
        scene.getStylesheets().addAll(
            DialogHelper.class.getResource("/styles/app.css").toExternalForm(),
            DialogHelper.class.getResource(tm.getColorCssPath()).toExternalForm()
        );

        stage.setScene(scene);

        closeBtn.setOnAction(e -> stage.close());
        footerClose.setOnAction(e -> stage.close());

        // Hover effect on header close
        closeBtn.setOnMouseEntered(e -> closeBtn.setStyle(
            "-fx-background-color: " + (dark ? "#ffffff12" : "#0000000a") + "; -fx-cursor: hand; -fx-padding: 6; -fx-background-radius: 4;"));
        closeBtn.setOnMouseExited(e -> closeBtn.setStyle(
            "-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6;"));

        stage.show();
        return stage;
    }

    /**
     * Styles any Dialog/Alert to match the app theme.
     * Removes the built-in header panel and applies app CSS.
     * Call this immediately after creating a Dialog, before showing it.
     *
     * Note: JavaFX does not allow changing StageStyle after the stage is shown,
     * so we hide the title bar via CSS and remove the header content instead.
     */
    public static <T> void style(Dialog<T> dialog) {
        dialog.setHeaderText(null);
        dialog.getDialogPane().setGraphic(null);

        dialog.getDialogPane().sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene == null) return;
            String appCss = DialogHelper.class.getResource("/styles/app.css").toExternalForm();
            String colorCss = DialogHelper.class.getResource(tm.getColorCssPath()).toExternalForm();
            if (!scene.getStylesheets().contains(appCss))
                scene.getStylesheets().addAll(appCss, colorCss);
        });

        dialog.setOnShown(e -> {
            dialog.getDialogPane().setHeader(null);
            dialog.getDialogPane().setGraphic(null);

            Stage stage = (Stage) dialog.getDialogPane().getScene().getWindow();
            stage.setTitle("");
            stripWin32TitleBar(stage);
        });
    }

    /** Removes the Win32 title bar from a JavaFX Stage after it is shown. */
    private static void stripWin32TitleBar(Stage stage) {
        try {
            // Get the HWND via the stage's title — temporarily unique
            String marker = "dlg-" + System.nanoTime();
            stage.setTitle(marker);
            WinDef.HWND hwnd = User32.INSTANCE.FindWindow(null, marker);
            stage.setTitle("");
            if (hwnd == null) return;
            int style = User32.INSTANCE.GetWindowLong(hwnd, WinUser.GWL_STYLE);
            // Remove WS_CAPTION (0xC00000) which includes the title bar and border chrome
            style &= ~0x00C00000;
            User32.INSTANCE.SetWindowLong(hwnd, WinUser.GWL_STYLE, style);
            // Force a frame recalculation
            int SWP_FLAGS = 0x0020 | 0x0002 | 0x0001 | 0x0040; // FRAMECHANGED|NOMOVE|NOSIZE|NOZORDER... wait
            User32.INSTANCE.SetWindowPos(hwnd, null, 0, 0, 0, 0,
                0x0001 | 0x0002 | 0x0004 | 0x0020); // SWP_NOSIZE|SWP_NOMOVE|SWP_NOZORDER|SWP_FRAMECHANGED
        } catch (Exception ignored) {}
    }

    /**
     * Convenience: create a styled Alert.
     */
    public static javafx.scene.control.Alert alert(
            javafx.scene.control.Alert.AlertType type,
            String title, String message) {
        javafx.scene.control.Alert a = new javafx.scene.control.Alert(type);
        a.setTitle(title);
        a.setHeaderText(null);
        a.setContentText(message);
        style(a);
        return a;
    }
}
