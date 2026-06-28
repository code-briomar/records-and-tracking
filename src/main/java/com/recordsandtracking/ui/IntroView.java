package com.recordsandtracking.ui;

import java.io.InputStream;
import com.recordsandtracking.util.AppVersion;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import javafx.application.Platform;
import javafx.scene.layout.StackPane;

import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

public class IntroView {
    private final BorderPane root;
    private final Runnable onGetStarted;
    private final ThemeManager tm = ThemeManager.getInstance();

    private Label appLabel;
    private Label headline;
    private Label subheadline;
    private Button themeBtn;
    private FontIcon themeIcon;
    private Label versionBadge;
    private Region footerDivider;
    private Label footerLeft;
    private Hyperlink footerRight;

    public IntroView(Runnable onGetStarted) {
        this.onGetStarted = onGetStarted;
        this.root = new BorderPane();
        buildUI();
        
        // Listen to theme changes and update style
        tm.darkModeProperty().addListener((obs, oldVal, newVal) -> {
            Platform.runLater(this::updateThemeStyles);
        });
        updateThemeStyles();
    }

    private void buildUI() {
        // ── 1. Top Header Row ───────────────────────────────────────────────
        HBox header = new HBox();
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(24, 40, 24, 40));

        // Logo + App Name
        ImageView logo = new ImageView();
        logo.setFitWidth(32);
        logo.setFitHeight(32);
        logo.setPreserveRatio(true);
        InputStream iconIs = IntroView.class.getResourceAsStream("/icons/app.png");
        if (iconIs != null) {
            logo.setImage(new Image(iconIs, 32, 32, true, true));
        }

        appLabel = new Label("Records & Tracking");
        appLabel.setFont(Font.font("System", FontWeight.BOLD, 15));

        HBox brandBox = new HBox(12, logo, appLabel);
        brandBox.setAlignment(Pos.CENTER_LEFT);

        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);

        // Theme Toggle Button
        themeIcon = new FontIcon(Feather.SUN);
        themeIcon.setIconSize(18);
        
        themeBtn = new Button();
        themeBtn.setGraphic(themeIcon);
        themeBtn.setOnAction(e -> tm.toggle());

        header.getChildren().addAll(brandBox, headerSpacer, themeBtn);
        root.setTop(header);

        // ── 2. Center Hero Panel ───────────────────────────────────────────
        VBox heroContainer = new VBox(28);
        heroContainer.setAlignment(Pos.CENTER);
        heroContainer.setMaxWidth(540);
        heroContainer.setPadding(new Insets(40));

        // Headline
        headline = new Label("Court Records,\nSimplified.");
        headline.setFont(Font.font("System", FontWeight.BOLD, 46));
        headline.setTextAlignment(TextAlignment.CENTER);
        headline.setLineSpacing(6);

        // Subheadline
        subheadline = new Label(
                "A dedicated records and case tracking system for Kilungu Law Courts. Manage cases, track offender files, and synchronize information securely.");
        subheadline.setFont(Font.font("System", FontWeight.NORMAL, 15));
        subheadline.setTextAlignment(TextAlignment.CENTER);
        subheadline.setWrapText(true);
        subheadline.setLineSpacing(5);

        // CTA Area
        VBox ctaBox = new VBox(14);
        ctaBox.setAlignment(Pos.CENTER);

        Button startBtn = new Button("Sign In  →");
        startBtn.getStyleClass().add("accent");
        startBtn.setPrefWidth(220);
        startBtn.setPrefHeight(48);
        startBtn.setFont(Font.font("System", FontWeight.BOLD, 14));
        startBtn.setDefaultButton(true);
        startBtn.setOnAction(e -> onGetStarted.run());

        // Version badge
        versionBadge = new Label("v" + AppVersion.getVersion());
        versionBadge.setFont(Font.font("System", 10));

        ctaBox.getChildren().addAll(startBtn, versionBadge);

        heroContainer.getChildren().addAll(headline, subheadline, ctaBox);
        
        // Wrap center in a StackPane to center it properly
        StackPane centerWrapper = new StackPane(heroContainer);
        centerWrapper.setAlignment(Pos.CENTER);
        root.setCenter(centerWrapper);

        // ── 3. Footer ───────────────────────────────────────────────────────
        VBox footerContainer = new VBox();
        footerContainer.setAlignment(Pos.CENTER);
        footerContainer.setPadding(new Insets(0, 40, 24, 40));

        footerDivider = new Region();
        footerDivider.setPrefHeight(1);
        VBox.setMargin(footerDivider, new Insets(0, 0, 16, 0));

        HBox footerRow = new HBox();
        footerRow.setAlignment(Pos.CENTER);

        footerLeft = new Label("© 2026 Kilungu Law Courts. All rights reserved.");
        footerLeft.setFont(Font.font("System", 11));

        Region footerSpacer = new Region();
        HBox.setHgrow(footerSpacer, Priority.ALWAYS);

        footerRight = new Hyperlink("hello@courttrack.org");
        footerRight.setFont(Font.font("System", 11));
        footerRight.setPadding(Insets.EMPTY);
        footerRight.setStyle("-fx-underline: false; -fx-cursor: hand;");

        footerRow.getChildren().addAll(footerLeft, footerSpacer, footerRight);
        footerContainer.getChildren().addAll(footerDivider, footerRow);
        
        root.setBottom(footerContainer);
    }

    private void updateThemeStyles() {
        boolean isDark = tm.isDark();
        String bgColor = isDark ? "#191919" : "#f7f6f3";
        String textColor = isDark ? "#ffffffd0" : "#2f3537"; // BGR / sleeker dark color
        String mutedColor = isDark ? "#ffffff60" : "#808587";
        String borderStyle = "-fx-border-color: " + (isDark ? "#ffffff14" : "#e3e2de") + "; -fx-border-width: 1 0 0 0;";

        root.setStyle("-fx-background-color: " + bgColor + ";");

        appLabel.setTextFill(Color.web(textColor));
        headline.setTextFill(Color.web(textColor));
        subheadline.setTextFill(Color.web(mutedColor));

        themeIcon.setIconCode(isDark ? Feather.SUN : Feather.MOON);
        themeIcon.setIconColor(Color.web(textColor));
        themeBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 8; -fx-background-radius: 20;");

        versionBadge.setTextFill(Color.web(mutedColor));
        versionBadge.setStyle("-fx-background-color: " + (isDark ? "#ffffff0a" : "#0000000a") + "; -fx-background-radius: 4; -fx-padding: 3 8 3 8;");

        footerDivider.setStyle(borderStyle);
        footerLeft.setTextFill(Color.web(mutedColor));
        footerRight.setTextFill(Color.web(isDark ? "#2eaadc" : "#0f7b6c"));
    }

    public Parent getRoot() {
        return root;
    }
}
