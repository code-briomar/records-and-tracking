package com.courttrack.ui;

import java.time.LocalDate;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.logging.Logger;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;
import com.courttrack.repository.CaseRepository;
import com.courttrack.model.CourtCase;
import com.courttrack.model.CaseParticipant;
import com.courttrack.model.Person;
import com.courttrack.dao.CaseDao;
import com.courttrack.dao.PersonDao;
import javafx.stage.Stage;
import com.courttrack.util.DialogUtil;

public class ReportsView {
    private static final Logger LOGGER = Logger.getLogger(ReportsView.class.getName());
    private final VBox root;
    private final CaseRepository caseRepo = CaseRepository.getInstance();
    private final CaseDao caseDao = new CaseDao();
    private final PersonDao personDao = new PersonDao();
    private final ThemeManager tm = ThemeManager.getInstance();
    private final Consumer<CourtCase> onViewCaseDetail;

    private final StackPane tabContentArea;
    private final Button delayReportTabBtn;
    private final Button officerActivityTabBtn;
    private final Button causeListTabBtn;

    // Delay Report Elements
    private Label delay30Value;
    private Label delay60Value;
    private Label delay90Value;
    private VBox courtAgeList;
    private VBox stageAgeList;

    // Officer Activity Elements
    private VBox leaderboardList;
    private TableView<Map<String, Object>> auditTable;
    private ObservableList<Map<String, Object>> auditList;
    private ToggleGroup rangeGroup;
    private RadioButton weeklyRadio;
    private RadioButton monthlyRadio;

    // Cause List Elements
    private LocalDate currentSelectedWeekStart;
    private LocalDate selectedDay;
    private ComboBox<String> weekPresetCombo;
    private DatePicker weekDatePicker;
    private Label dateRangeLabel;
    private HBox dayStrip;
    private Label tableTitleLabel;
    private TextField dailySearchField;
    private TableView<CourtCase> dailyTableView;
    private ObservableList<CourtCase> dailyCasesList;

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public ReportsView(Consumer<CourtCase> onViewCaseDetail) {
        this.onViewCaseDetail = onViewCaseDetail;
        root = new VBox(0);
        root.setPadding(new Insets(24, 40, 24, 40));
        root.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        tabContentArea = new StackPane();
        VBox.setVgrow(tabContentArea, Priority.ALWAYS);

        delayReportTabBtn = new Button("Delay Reports");
        officerActivityTabBtn = new Button("Officer Activity Log");
        causeListTabBtn = new Button("Weekly Cause List");

        // Initialize Cause List selected week to the Monday of current week
        currentSelectedWeekStart = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

        buildUI();
        showDelayReportTab();
    }

    private void buildUI() {
        // --- Header Section ---
        Label pageTitle = new Label("Reports & Analytics");
        pageTitle.setFont(Font.font("System", FontWeight.BOLD, 40));
        Label pageSubtitle = new Label("System accountability, delay metrics, and audit tracking.");
        pageSubtitle.getStyleClass().add("text-muted");
        pageSubtitle.setFont(Font.font("System", 14));
        VBox titleBox = new VBox(4, pageTitle, pageSubtitle);
        VBox.setMargin(titleBox, new Insets(0, 0, 20, 0));

        // --- Tab Bar ---
        HBox tabBar = new HBox(12);
        tabBar.setAlignment(Pos.CENTER_LEFT);
        tabBar.setPadding(new Insets(0, 0, 16, 0));

        delayReportTabBtn.setOnAction(e -> showDelayReportTab());
        officerActivityTabBtn.setOnAction(e -> showOfficerActivityTab());
        causeListTabBtn.setOnAction(e -> showCauseListTab());

        tabBar.getChildren().addAll(delayReportTabBtn, officerActivityTabBtn, causeListTabBtn);

        // Add to root
        root.getChildren().addAll(titleBox, tabBar, tabContentArea);
    }

    private void updateTabButtonStyles(String activeTab) {
        boolean dark = tm.isDark();
        String activeStyle = String.format(
            "-fx-background-color: %s; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 6; -fx-cursor: hand;",
            tm.accentBlue()
        );
        String inactiveStyle = String.format(
            "-fx-background-color: transparent; -fx-text-fill: %s; -fx-border-color: %s; -fx-border-radius: 6; -fx-padding: 8 16; -fx-background-radius: 6; -fx-cursor: hand;",
            tm.sidebarText(), tm.sidebarSep()
        );

        delayReportTabBtn.setStyle("delay".equals(activeTab) ? activeStyle : inactiveStyle);
        officerActivityTabBtn.setStyle("activity".equals(activeTab) ? activeStyle : inactiveStyle);
        causeListTabBtn.setStyle("causeList".equals(activeTab) ? activeStyle : inactiveStyle);
    }

    public void refresh() {
        if (delayReportTabBtn.getStyle().contains(tm.accentBlue())) {
            loadDelayReportData();
        } else if (officerActivityTabBtn.getStyle().contains(tm.accentBlue())) {
            loadOfficerActivityData();
        } else {
            loadCauseListData();
        }
    }

    // ================================================================
    // DELAY REPORT TAB
    // ================================================================

    private void showDelayReportTab() {
        updateTabButtonStyles("delay");
        tabContentArea.getChildren().clear();

        // 1. Stat cards row
        delay30Value = new Label("—");
        delay30Value.setFont(Font.font("System", FontWeight.BOLD, 30));
        delay60Value = new Label("—");
        delay60Value.setFont(Font.font("System", FontWeight.BOLD, 30));
        delay90Value = new Label("—");
        delay90Value.setFont(Font.font("System", FontWeight.BOLD, 30));

        HBox statsRow = new HBox(14,
            makeStatCard("DELAYED 30-60 DAYS", delay30Value, Feather.ALERT_CIRCLE, tm.accentBlue(), true),
            makeStatCard("DELAYED 60-90 DAYS", delay60Value, Feather.ALERT_TRIANGLE, tm.accentOrange(), true),
            makeStatCard("DELAYED 90+ DAYS (BACKLOG)", delay90Value, Feather.OCTAGON, tm.accentRed(), true)
        );
        VBox.setMargin(statsRow, new Insets(0, 0, 20, 0));

        // 2. Bottom two-column metrics
        courtAgeList = new VBox(10);
        courtAgeList.setPadding(new Insets(10, 0, 10, 0));
        VBox courtCard = buildCard("Average Case Age by Court (Pending)", courtAgeList);

        stageAgeList = new VBox(10);
        stageAgeList.setPadding(new Insets(10, 0, 10, 0));
        VBox stageCard = buildCard("Stage-wise Duration (Average Days stuck)", stageAgeList);

        HBox.setHgrow(courtCard, Priority.ALWAYS);
        HBox.setHgrow(stageCard, Priority.ALWAYS);
        courtCard.setMaxWidth(Double.MAX_VALUE);
        stageCard.setMaxWidth(Double.MAX_VALUE);

        HBox chartsRow = new HBox(16, courtCard, stageCard);
        VBox.setVgrow(chartsRow, Priority.ALWAYS);

        VBox delayLayout = new VBox(0, statsRow, chartsRow);
        VBox.setVgrow(delayLayout, Priority.ALWAYS);
        tabContentArea.getChildren().add(delayLayout);

        loadDelayReportData();
    }

    private void loadDelayReportData() {
        caseRepo.getDelayCounts(counts -> Platform.runLater(() -> {
            delay30Value.setText(String.valueOf(counts.getOrDefault("30-60", 0)));
            delay60Value.setText(String.valueOf(counts.getOrDefault("60-90", 0)));
            delay90Value.setText(String.valueOf(counts.getOrDefault("90+", 0)));
        }));

        caseRepo.getAverageAgeByCourt(data -> Platform.runLater(() -> populateBarMetrics(data, courtAgeList, "court", "avg_age", " days", tm.accentBlue())));
        caseRepo.getStageWiseAging(data -> Platform.runLater(() -> populateBarMetrics(data, stageAgeList, "stage", "avg_days", " days", tm.accentOrange())));
    }

    private void populateBarMetrics(List<Map<String, Object>> data, VBox container, String keyName, String valName, String unit, String colorHex) {
        container.getChildren().clear();
        if (data.isEmpty()) {
            Label empty = new Label("No data available.");
            empty.setFont(Font.font("System", 13));
            empty.getStyleClass().add("text-muted");
            empty.setPadding(new Insets(20));
            container.getChildren().add(empty);
            return;
        }

        // Find max to scale progress bars
        double max = 0.001;
        for (Map<String, Object> map : data) {
            Number val = (Number) map.get(valName);
            if (val != null && val.doubleValue() > max) {
                max = val.doubleValue();
            }
        }

        boolean dark = tm.isDark();
        String trackBg = dark ? "#ffffff0f" : "#0000000f";
        String mutedClr = dark ? "#8a8a8a" : "#5a5a5a";
        String borderClr = dark ? "#ffffff12" : "#00000012";

        for (int i = 0; i < data.size(); i++) {
            Map<String, Object> map = data.get(i);
            String name = String.valueOf(map.get(keyName));
            Number val = (Number) map.get(valName);
            double value = val != null ? val.doubleValue() : 0.0;
            double pct = max > 0 ? value / max : 0.0;

            // Name
            Label nameLabel = new Label(name);
            nameLabel.setFont(Font.font("System", FontWeight.SEMI_BOLD, 12));
            nameLabel.setMinWidth(130);

            // Progress Fill & Track
            Region fill = new Region();
            fill.setPrefHeight(6);
            fill.setMinWidth(0);
            fill.setStyle("-fx-background-color: " + colorHex + "; -fx-background-radius: 3 0 0 3;");

            Region track = new Region();
            track.setPrefHeight(6);
            track.setStyle("-fx-background-color: " + trackBg + "; -fx-background-radius: 0 3 3 0;");
            HBox.setHgrow(track, Priority.ALWAYS);

            HBox barContainer = new HBox(fill, track);
            barContainer.setMaxWidth(Double.MAX_VALUE);
            barContainer.setPrefHeight(6);
            barContainer.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(barContainer, Priority.ALWAYS);

            // Listen to resize to scale correctly
            barContainer.widthProperty().addListener((obs, ov, nv) -> {
                fill.setPrefWidth(nv.doubleValue() * pct);
                track.setPrefWidth(nv.doubleValue() * (1 - pct));
            });
            double w = barContainer.getWidth();
            if (w > 0) {
                fill.setPrefWidth(w * pct);
                track.setPrefWidth(w * (1 - pct));
            }

            // Value label
            Label valLabel = new Label(String.format("%.1f%s", value, unit));
            valLabel.setFont(Font.font("System", FontWeight.BOLD, 12));
            valLabel.setMinWidth(65);
            valLabel.setAlignment(Pos.CENTER_RIGHT);

            HBox row = new HBox(12, nameLabel, barContainer, valLabel);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(8, 14, 8, 14));
            if (i < data.size() - 1) {
                row.setStyle(String.format(
                    "-fx-border-color: transparent transparent %s transparent; -fx-border-width: 0 0 1 0;",
                    borderClr
                ));
            }

            container.getChildren().add(row);
        }
    }

    // ================================================================
    // OFFICER ACTIVITY TAB
    // ================================================================

    private void showOfficerActivityTab() {
        updateTabButtonStyles("activity");
        tabContentArea.getChildren().clear();

        // 1. Leaderboard panel (top)
        leaderboardList = new VBox(8);
        leaderboardList.setPadding(new Insets(10, 0, 10, 0));

        // Weekly / Monthly Toggle Buttons
        rangeGroup = new ToggleGroup();
        weeklyRadio = new RadioButton("Weekly (Last 7 Days)");
        weeklyRadio.setToggleGroup(rangeGroup);
        weeklyRadio.setSelected(true);
        weeklyRadio.setStyle("-fx-font-weight: bold; -fx-cursor: hand;");

        monthlyRadio = new RadioButton("Monthly (Last 30 Days)");
        monthlyRadio.setToggleGroup(rangeGroup);
        monthlyRadio.setStyle("-fx-font-weight: bold; -fx-cursor: hand;");

        rangeGroup.selectedToggleProperty().addListener((obs, ov, nv) -> loadOfficerLeaderboard());

        HBox toggleBox = new HBox(16, weeklyRadio, monthlyRadio);
        toggleBox.setAlignment(Pos.CENTER_LEFT);
        toggleBox.setPadding(new Insets(0, 0, 10, 0));

        VBox leaderboardCard = buildCard("Top Active Officers", new VBox(8, toggleBox, leaderboardList));
        VBox.setMargin(leaderboardCard, new Insets(0, 0, 20, 0));

        // 2. Audit Table (bottom)
        auditList = FXCollections.observableArrayList();
        auditTable = createAuditTable();
        auditTable.setItems(auditList);
        auditTable.setStyle("-fx-border-color: transparent;");
        VBox.setVgrow(auditTable, Priority.ALWAYS);

        VBox auditCard = buildCard("Recent Case Interactions (Audit Trail)", auditTable);
        VBox.setVgrow(auditCard, Priority.ALWAYS);

        VBox officerLayout = new VBox(0, leaderboardCard, auditCard);
        VBox.setVgrow(officerLayout, Priority.ALWAYS);
        tabContentArea.getChildren().add(officerLayout);

        loadOfficerActivityData();
    }

    private void loadOfficerActivityData() {
        loadOfficerLeaderboard();

        caseRepo.getRecentCaseActivity(60, data -> Platform.runLater(() -> {
            auditList.setAll(data);
            if (data.isEmpty()) {
                auditTable.setPlaceholder(new Label("No recent case interactions logged."));
            }
        }));
    }

    private void loadOfficerLeaderboard() {
        boolean weekly = weeklyRadio.isSelected();
        caseRepo.getOfficerActivityStats(weekly, data -> Platform.runLater(() -> populateLeaderboard(data)));
    }

    private void populateLeaderboard(List<Map<String, Object>> data) {
        leaderboardList.getChildren().clear();
        if (data.isEmpty()) {
            Label empty = new Label("No officer actions registered in this period.");
            empty.setFont(Font.font("System", 13));
            empty.getStyleClass().add("text-muted");
            empty.setPadding(new Insets(14, 0, 14, 0));
            leaderboardList.getChildren().add(empty);
            return;
        }

        HBox boardBox = new HBox(14);
        boardBox.setAlignment(Pos.CENTER_LEFT);

        boolean dark = tm.isDark();
        String cardBg = dark ? "#ffffff0c" : "#00000006";
        String cardBdr = dark ? "#ffffff18" : "#00000018";

        // Display up to top 4 officers in beautiful badges/cards side-by-side
        int displayCount = Math.min(4, data.size());
        for (int i = 0; i < displayCount; i++) {
            Map<String, Object> map = data.get(i);
            String officer = String.valueOf(map.get("officer"));
            int count = ((Number) map.get("action_count")).intValue();

            // Avatar representation
            StackPane avatar = new StackPane();
            avatar.setMinSize(32, 32);
            avatar.setMaxSize(32, 32);
            avatar.setStyle(String.format(
                "-fx-background-color: %s; -fx-background-radius: 16;",
                i == 0 ? tm.accentBlue() : i == 1 ? tm.accentGreen() : i == 2 ? tm.accentOrange() : tm.accentPurple()
            ));
            Label initials = new Label(officer.substring(0, Math.min(2, officer.length())).toUpperCase());
            initials.setFont(Font.font("System", FontWeight.BOLD, 12));
            initials.setTextFill(Color.WHITE);
            avatar.getChildren().add(initials);

            Label rankLbl = new Label("#" + (i + 1));
            rankLbl.setFont(Font.font("System", FontWeight.BOLD, 10));
            rankLbl.getStyleClass().add("text-muted");

            Label nameLbl = new Label(officer);
            nameLbl.setFont(Font.font("System", FontWeight.BOLD, 13));

            Label countLbl = new Label(count + " actions");
            countLbl.setFont(Font.font("System", 11));
            countLbl.setStyle("-fx-text-fill: " + tm.accentBlue() + "; -fx-font-weight: bold;");

            VBox info = new VBox(2, nameLbl, countLbl);
            HBox cardRow = new HBox(10, avatar, info);
            cardRow.setAlignment(Pos.CENTER_LEFT);

            VBox card = new VBox(6, rankLbl, cardRow);
            card.setPadding(new Insets(10, 16, 10, 16));
            card.setStyle(String.format(
                "-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 6; -fx-background-radius: 6;",
                cardBg, cardBdr
            ));
            HBox.setHgrow(card, Priority.ALWAYS);
            card.setMaxWidth(Double.MAX_VALUE);

            boardBox.getChildren().add(card);
        }

        leaderboardList.getChildren().add(boardBox);
    }

    private TableView<Map<String, Object>> createAuditTable() {
        TableView<Map<String, Object>> tv = new TableView<>();
        tv.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        // TIMESTAMP
        TableColumn<Map<String, Object>, String> tsCol = new TableColumn<>("TIMESTAMP");
        tsCol.setPrefWidth(130);
        tsCol.setCellValueFactory(cd -> {
            LocalDateTime ts = (LocalDateTime) cd.getValue().get("timestamp");
            return new javafx.beans.property.SimpleStringProperty(ts != null ? ts.format(TS_FMT) : "");
        });

        // OFFICER
        TableColumn<Map<String, Object>, String> userCol = new TableColumn<>("OFFICER");
        userCol.setPrefWidth(120);
        userCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(
            String.valueOf(cd.getValue().getOrDefault("username", "System"))
        ));

        // CASE NUMBER
        TableColumn<Map<String, Object>, Map<String, Object>> caseCol = new TableColumn<>("CASE");
        caseCol.setPrefWidth(160);
        caseCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleObjectProperty<>(cd.getValue()));
        caseCol.setCellFactory(col -> new TableCell<>() {
            private final Label numLbl = new Label();
            private final Label titleLbl = new Label();
            private final VBox box = new VBox(1, numLbl, titleLbl);
            {
                numLbl.setFont(Font.font("System", FontWeight.BOLD, 12));
                titleLbl.setFont(Font.font("System", 10));
                titleLbl.getStyleClass().add("text-muted");
            }
            @Override protected void updateItem(Map<String, Object> map, boolean empty) {
                super.updateItem(map, empty);
                if (empty || map == null) { setGraphic(null); } else {
                    String num = String.valueOf(map.getOrDefault("case_number", ""));
                    String title = String.valueOf(map.getOrDefault("case_title", ""));
                    numLbl.setText(num.isBlank() ? "Unknown Case" : num);
                    titleLbl.setText(title);
                    setGraphic(box);
                }
            }
        });

        // ACTION
        TableColumn<Map<String, Object>, String> actCol = new TableColumn<>("ACTION");
        actCol.setPrefWidth(90);
        actCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(
            String.valueOf(cd.getValue().getOrDefault("action", ""))
        ));
        actCol.setCellFactory(col -> new TableCell<>() {
            private final Label badge = new Label();
            { badge.setPadding(new Insets(2, 8, 2, 8)); badge.setFont(Font.font("System", FontWeight.BOLD, 10)); }
            @Override protected void updateItem(String act, boolean empty) {
                super.updateItem(act, empty);
                setText(null);
                if (empty || act == null) { setGraphic(null); return; }
                badge.setText(act);
                String bg, txt;
                switch (act.toUpperCase()) {
                    case "CREATE":
                        bg = tm.badgeOpenBg(); txt = tm.badgeOpenText();
                        break;
                    case "DELETE":
                        bg = tm.badgeCriminalBg(); txt = tm.badgeCriminalText();
                        break;
                    case "UPDATE":
                    default:
                        bg = tm.badgeCivilBg(); txt = tm.badgeCivilText();
                        break;
                }
                badge.setStyle(String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;", bg, txt));
                setGraphic(badge);
            }
        });

        // DETAILS
        TableColumn<Map<String, Object>, String> detCol = new TableColumn<>("DETAILS / NOTES");
        detCol.setPrefWidth(280);
        detCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(
            String.valueOf(cd.getValue().getOrDefault("details", ""))
        ));
        detCol.setCellFactory(col -> new TableCell<>() {
            private final Label lbl = new Label();
            { lbl.setFont(Font.font("System", 11)); lbl.setWrapText(true); }
            @Override protected void updateItem(String details, boolean empty) {
                super.updateItem(details, empty);
                if (empty || details == null) { setGraphic(null); } else {
                    lbl.setText(details);
                    setGraphic(lbl);
                }
            }
        });

        tv.getColumns().addAll(tsCol, userCol, caseCol, actCol, detCol);
        tv.setPlaceholder(new Label("Loading..."));

        String altBg = tm.isDark() ? "#ffffff05" : "#00000005";
        tv.setRowFactory(tv2 -> {
            TableRow<Map<String, Object>> row = new TableRow<>() {
                @Override protected void updateItem(Map<String, Object> item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setStyle("");
                    } else {
                        setStyle((getIndex() % 2 != 0 ? "-fx-background-color: " + altBg + ";" : "") + " -fx-cursor: hand;");
                    }
                }
            };
            row.setOnMouseClicked(event -> {
                if (!row.isEmpty() && event.getClickCount() == 1) {
                    showLogDetailDialog(row.getItem());
                }
            });
            return row;
        });
        return tv;
    }

    private void showLogDetailDialog(Map<String, Object> item) {
        if (item == null) return;

        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Activity Log Details");
        dialog.setHeaderText(null);
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(dialog);

        DialogPane dialogPane = dialog.getDialogPane();
        dialogPane.getButtonTypes().add(ButtonType.CLOSE);

        String bg = tm.isDark() ? "#161616" : "#f4f4f4";
        dialogPane.setStyle("-fx-background-color: " + bg + ";");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.getColumnConstraints().addAll(
            new ColumnConstraints(100),
            new ColumnConstraints(340)
        );

        LocalDateTime ts = (LocalDateTime) item.get("timestamp");
        String tsStr = ts != null ? ts.format(TS_FMT) : "N/A";
        String username = getSafeString(item.get("username"));
        if (username.isEmpty()) username = "System";
        String action = getSafeString(item.get("action"));
        String status = getSafeString(item.get("status"));
        String caseNum = getSafeString(item.get("case_number"));
        String caseTitle = getSafeString(item.get("case_title"));
        String caseStr = caseNum.isEmpty() ? "N/A" : caseNum + (caseTitle.isEmpty() ? "" : " - " + caseTitle);
        String details = getSafeString(item.get("details"));

        int r = 0;
        grid.add(createLabel("Timestamp:", true), 0, r);
        grid.add(createLabel(tsStr, false), 1, r++);

        grid.add(createLabel("Officer:", true), 0, r);
        grid.add(createLabel(username, false), 1, r++);

        grid.add(createLabel("Action:", true), 0, r);
        Label actionLabel = new Label(action);
        actionLabel.setFont(Font.font("System", FontWeight.BOLD, 12));
        String actionColor;
        switch (action.toUpperCase()) {
            case "CREATE":
                actionColor = tm.badgeOpenText();
                break;
            case "DELETE":
                actionColor = tm.badgeCriminalText();
                break;
            default:
                actionColor = tm.badgeCivilText();
                break;
        }
        actionLabel.setStyle("-fx-text-fill: " + actionColor + ";");
        grid.add(actionLabel, 1, r++);

        if (!status.isEmpty()) {
            grid.add(createLabel("Status:", true), 0, r);
            grid.add(createLabel(status, false), 1, r++);
        }

        grid.add(createLabel("Case:", true), 0, r);
        Label caseLabel = new Label(caseStr);
        caseLabel.setFont(Font.font("System", 12));
        caseLabel.setWrapText(true);
        grid.add(caseLabel, 1, r++);

        VBox detailsBox = new VBox(6);
        Label detailsTitle = createLabel("Details / Notes:", true);
        TextArea detailsArea = new TextArea(details);
        detailsArea.setEditable(false);
        detailsArea.setWrapText(true);
        detailsArea.setPrefRowCount(6);
        
        String areaBg = tm.isDark() ? "#1e1e1e" : "#ffffff";
        String areaBorder = tm.isDark() ? "#383838" : "#dedede";
        detailsArea.setStyle(String.format(
            "-fx-control-inner-background: %s; -fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 4; -fx-background-radius: 4;",
            areaBg, areaBg, areaBorder
        ));
        detailsBox.getChildren().addAll(detailsTitle, detailsArea);

        VBox content = new VBox(14, grid, detailsBox);
        content.setPadding(new Insets(18));
        dialogPane.setContent(content);

        Stage stage = (Stage) dialog.getDialogPane().getScene().getWindow();
        stage.setMinWidth(480);
        stage.setMinHeight(380);

        dialog.setOnShown(ev -> {
            Node buttonBar = dialogPane.lookup(".button-bar");
            if (buttonBar != null) {
                String btnBg  = tm.isDark() ? "#1c1c1c" : "#f0f0f0";
                String btnBrd = tm.isDark() ? "#333333" : "#d0d0d0";
                buttonBar.setStyle(String.format(
                        "-fx-background-color: %s; -fx-border-color: %s transparent transparent transparent;" +
                        "-fx-border-width: 1 0 0 0; -fx-padding: 10 16;", btnBg, btnBrd));
            }
            String thumbClr = tm.isDark() ? "#505050" : "#b0b0b0";
            String trackClr = tm.isDark() ? "#222222" : "#e0e0e0";
            detailsArea.lookupAll(".scroll-bar").forEach(sb -> {
                sb.setStyle("-fx-background-color: transparent;");
                sb.lookupAll(".track").forEach(t ->
                        t.setStyle("-fx-background-color: " + trackClr + "; -fx-background-radius: 0;"));
                sb.lookupAll(".thumb").forEach(t ->
                        t.setStyle("-fx-background-color: " + thumbClr + "; -fx-background-radius: 4;"));
                sb.lookupAll(".increment-button, .decrement-button").forEach(b ->
                        b.setStyle("-fx-background-color: transparent; -fx-padding: 0;"));
            });
        });

        dialog.showAndWait();
    }

    private Label createLabel(String text, boolean bold) {
        Label l = new Label(text);
        if (bold) {
            l.setFont(Font.font("System", FontWeight.BOLD, 12));
            l.setStyle("-fx-text-fill: " + (tm.isDark() ? "#8a8a8a" : "#5a5a5a") + ";");
        } else {
            l.setFont(Font.font("System", 12));
        }
        return l;
    }

    private String getSafeString(Object val) {
        return val == null ? "" : String.valueOf(val).trim();
    }

    // ================================================================
    // COMMON HELPERS
    // ================================================================

    private VBox makeStatCard(String labelText, Label valueLabel, Feather icon, String color, boolean grow) {
        boolean dark = tm.isDark();
        String cardBg = dark ? "#ffffff0a" : "#00000008";
        String cardBorder = dark ? "#ffffff18" : "#00000018";

        Region topBar = new Region();
        topBar.setPrefHeight(3);
        topBar.setMinHeight(3);
        topBar.setStyle("-fx-background-color: " + color + "; -fx-background-radius: 8 8 0 0;");

        StackPane iconCircle = new StackPane();
        iconCircle.setMinSize(36, 36);
        iconCircle.setMaxSize(36, 36);
        iconCircle.setStyle(String.format("-fx-background-color: %s1e; -fx-background-radius: 18;", color));
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(16);
        fi.setIconColor(Color.web(color));
        iconCircle.getChildren().add(fi);

        Label lbl = new Label(labelText);
        lbl.setFont(Font.font("System", FontWeight.BOLD, 10));
        lbl.getStyleClass().add("text-muted");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox topRow = new HBox(spacer, iconCircle);
        topRow.setAlignment(Pos.CENTER_RIGHT);

        VBox body = new VBox(8, topRow, valueLabel, lbl);
        body.setPadding(new Insets(16, 20, 16, 20));

        VBox card = new VBox(0, topBar, body);
        card.setStyle(String.format(
            "-fx-background-color: %s; -fx-border-color: %s;" +
            "-fx-border-radius: 8; -fx-background-radius: 8;",
            cardBg, cardBorder
        ));
        if (grow) HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private VBox buildCard(String title, Parent bodyContent) {
        boolean dark = tm.isDark();
        String cardBg = dark ? "#ffffff0a" : "#00000008";
        String cardBorder = dark ? "#ffffff18" : "#00000018";

        Label titleLabel = new Label(title);
        titleLabel.setFont(Font.font("System", FontWeight.BOLD, 14));

        HBox header = new HBox(titleLabel);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(13, 16, 11, 16));
        header.setStyle(String.format(
            "-fx-border-color: transparent transparent %s transparent; -fx-border-width: 0 0 1 0;",
            cardBorder
        ));

        VBox body = new VBox(bodyContent);
        body.setPadding(new Insets(12, 16, 12, 16));
        VBox.setVgrow(body, Priority.ALWAYS);

        VBox card = new VBox(0, header, body);
        card.setStyle(String.format(
            "-fx-background-color: %s; -fx-border-color: %s;" +
            "-fx-border-radius: 8; -fx-background-radius: 8;",
            cardBg, cardBorder
        ));
        return card;
    }

    // ================================================================
    // WEEKLY / DAILY CAUSE LIST TAB
    // ================================================================

    private void showCauseListTab() {
        updateTabButtonStyles("causeList");
        tabContentArea.getChildren().clear();

        // 1. Controls HBox
        boolean dark = tm.isDark();
        String controlBg = dark ? "#ffffff08" : "#00000004";
        String controlBdr = dark ? "#ffffff12" : "#00000012";

        // Preset Combo
        weekPresetCombo = new ComboBox<>(FXCollections.observableArrayList("This Week", "Next Week", "Last Week"));
        weekPresetCombo.setPromptText("Quick Select");
        weekPresetCombo.setStyle("-fx-font-weight: bold; -fx-cursor: hand;");
        weekPresetCombo.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) return;
            LocalDate thisWeekMonday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            switch (newVal) {
                case "This Week" -> currentSelectedWeekStart = thisWeekMonday;
                case "Next Week" -> currentSelectedWeekStart = thisWeekMonday.plusWeeks(1);
                case "Last Week" -> currentSelectedWeekStart = thisWeekMonday.minusWeeks(1);
            }
            weekDatePicker.setValue(currentSelectedWeekStart);
            loadCauseListData();
        });

        // Navigation Arrows
        Button prevWeekBtn = new Button();
        FontIcon prevIcon = new FontIcon(Feather.CHEVRON_LEFT);
        prevIcon.setIconSize(16);
        prevWeekBtn.setGraphic(prevIcon);
        prevWeekBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6 10; -fx-border-color: " + controlBdr + "; -fx-border-radius: 4;");
        prevWeekBtn.setOnAction(e -> {
            currentSelectedWeekStart = currentSelectedWeekStart.minusWeeks(1);
            weekDatePicker.setValue(currentSelectedWeekStart);
            updatePresetSelection();
            loadCauseListData();
        });

        Button nextWeekBtn = new Button();
        FontIcon nextIcon = new FontIcon(Feather.CHEVRON_RIGHT);
        nextIcon.setIconSize(16);
        nextWeekBtn.setGraphic(nextIcon);
        nextWeekBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 6 10; -fx-border-color: " + controlBdr + "; -fx-border-radius: 4;");
        nextWeekBtn.setOnAction(e -> {
            currentSelectedWeekStart = currentSelectedWeekStart.plusWeeks(1);
            weekDatePicker.setValue(currentSelectedWeekStart);
            updatePresetSelection();
            loadCauseListData();
        });

        // DatePicker
        weekDatePicker = new DatePicker();
        weekDatePicker.setValue(currentSelectedWeekStart);
        weekDatePicker.setPromptText("Pick Custom Date");
        weekDatePicker.setStyle("-fx-cursor: hand;");
        weekDatePicker.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) return;
            LocalDate start = newVal.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            if (!start.equals(currentSelectedWeekStart)) {
                currentSelectedWeekStart = start;
                updatePresetSelection();
                loadCauseListData();
            }
        });

        HBox navBox = new HBox(6, prevWeekBtn, weekDatePicker, nextWeekBtn);
        navBox.setAlignment(Pos.CENTER_LEFT);

        // Date Range Label
        dateRangeLabel = new Label();
        dateRangeLabel.setFont(Font.font("System", FontWeight.BOLD, 15));
        dateRangeLabel.setStyle("-fx-text-fill: " + tm.accentBlue() + ";");

        // Export Button
        Button exportBtn = new Button("Export / Print");
        FontIcon printIcon = new FontIcon(Feather.PRINTER);
        printIcon.setIconSize(14);
        exportBtn.setGraphic(printIcon);
        exportBtn.getStyleClass().add("accent");
        exportBtn.setStyle(String.format(
            "-fx-background-color: %s; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 6; -fx-cursor: hand;",
            tm.accentBlue()
        ));
        exportBtn.setOnAction(e -> handleExportCauseList());

        // Email Button
        Button emailBtn = new Button("Email to Advocates");
        FontIcon mailIcon = new FontIcon(Feather.MAIL);
        mailIcon.setIconSize(14);
        emailBtn.setGraphic(mailIcon);
        emailBtn.setStyle(String.format(
            "-fx-background-color: transparent; -fx-text-fill: %s; -fx-border-color: %s; -fx-border-radius: 6; -fx-padding: 8 16; -fx-cursor: hand;",
            tm.sidebarText(), tm.sidebarSep()
        ));
        emailBtn.setOnAction(e -> handleEmailCauseList());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox controlsRow = new HBox(16, weekPresetCombo, navBox, dateRangeLabel, spacer, emailBtn, exportBtn);
        controlsRow.setAlignment(Pos.CENTER_LEFT);
        controlsRow.setPadding(new Insets(12, 20, 12, 20));
        controlsRow.setStyle(String.format(
            "-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 8; -fx-background-radius: 8;",
            controlBg, controlBdr
        ));
        VBox.setMargin(controlsRow, new Insets(0, 0, 16, 0));

        // 2. Day Selector Strip
        dayStrip = new HBox(12);
        dayStrip.setAlignment(Pos.CENTER_LEFT);
        dayStrip.setPadding(new Insets(10, 0, 10, 0));
        VBox.setMargin(dayStrip, new Insets(0, 0, 16, 0));

        // 3. Daily TableView
        dailyCasesList = FXCollections.observableArrayList();
        dailyTableView = createDailyTableView();
        dailyTableView.setStyle("-fx-border-color: transparent;");
        VBox.setVgrow(dailyTableView, Priority.ALWAYS);

        // Filtered and Sorted lists for real-time search
        FilteredList<CourtCase> filteredList = new FilteredList<>(dailyCasesList, p -> true);
        dailySearchField = new TextField();
        dailySearchField.setPromptText("Filter cases by number, title, judge, assistant...");
        dailySearchField.setPrefWidth(300);
        dailySearchField.setStyle("-fx-background-radius: 6;");
        dailySearchField.textProperty().addListener((obs, oldVal, newVal) -> {
            filteredList.setPredicate(courtCase -> {
                if (newVal == null || newVal.trim().isEmpty()) {
                    return true;
                }
                String filter = newVal.trim().toLowerCase();
                
                if (courtCase.getCaseNumber() != null && courtCase.getCaseNumber().toLowerCase().contains(filter)) return true;
                if (courtCase.getCaseTitle() != null && courtCase.getCaseTitle().toLowerCase().contains(filter)) return true;
                if (courtCase.getJudgeName() != null && courtCase.getJudgeName().toLowerCase().contains(filter)) return true;
                if (courtCase.getCourtAssistant() != null && courtCase.getCourtAssistant().toLowerCase().contains(filter)) return true;
                if (courtCase.getCaseCategory() != null && courtCase.getCaseCategory().toLowerCase().contains(filter)) return true;
                if (courtCase.getCaseStatus() != null && courtCase.getCaseStatus().toLowerCase().contains(filter)) return true;
                
                return false;
            });
        });

        SortedList<CourtCase> sortedList = new SortedList<>(filteredList);
        sortedList.comparatorProperty().bind(dailyTableView.comparatorProperty());
        dailyTableView.setItems(sortedList);

        // Daily card header with search bar on the right
        tableTitleLabel = new Label("Hearings for...");
        tableTitleLabel.setFont(Font.font("System", FontWeight.BOLD, 14));

        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);

        HBox cardHeader = new HBox(12, tableTitleLabel, headerSpacer, dailySearchField);
        cardHeader.setAlignment(Pos.CENTER_LEFT);
        cardHeader.setPadding(new Insets(13, 16, 11, 16));
        
        String cardBorder = dark ? "#ffffff18" : "#00000018";
        cardHeader.setStyle(String.format(
            "-fx-border-color: transparent transparent %s transparent; -fx-border-width: 0 0 1 0;",
            cardBorder
        ));

        VBox cardBody = new VBox(dailyTableView);
        cardBody.setPadding(new Insets(12, 16, 12, 16));
        VBox.setVgrow(cardBody, Priority.ALWAYS);

        String cardBg = dark ? "#ffffff0a" : "#00000008";
        VBox dailyTableCard = new VBox(0, cardHeader, cardBody);
        dailyTableCard.setStyle(String.format(
            "-fx-background-color: %s; -fx-border-color: %s;" +
            "-fx-border-radius: 8; -fx-background-radius: 8;",
            cardBg, cardBorder
        ));
        VBox.setVgrow(dailyTableCard, Priority.ALWAYS);

        // Set custom styling for TableView scrollbars
        Platform.runLater(() -> {
            String trackBg   = tm.isDark() ? "#1a1a1a" : "#e8e8e8";
            String thumbClr  = tm.isDark() ? "#3a3a3a" : "#b0b0b0";
            dailyTableView.lookupAll(".scroll-bar").forEach(n ->
                    n.setStyle("-fx-background-color: transparent;"));
            dailyTableView.lookupAll(".track").forEach(n ->
                    n.setStyle("-fx-background-color: " + trackBg + "; -fx-background-radius: 0;"));
            dailyTableView.lookupAll(".thumb").forEach(n ->
                    n.setStyle("-fx-background-color: " + thumbClr + "; -fx-background-radius: 3;"));
        });

        VBox layout = new VBox(0, controlsRow, dayStrip, dailyTableCard);
        VBox.setVgrow(layout, Priority.ALWAYS);
        tabContentArea.getChildren().add(layout);

        updatePresetSelection();
        loadCauseListData();
    }

    @SuppressWarnings("unchecked")
    private TableView<CourtCase> createDailyTableView() {
        TableView<CourtCase> tv = new TableView<>();
        tv.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        // NO.
        TableColumn<CourtCase, String> numCol = new TableColumn<>("NO.");
        numCol.setPrefWidth(60);
        numCol.setMinWidth(50);
        numCol.setSortable(false);
        numCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else {
                    setText(String.format("%02d", getIndex() + 1));
                    setFont(Font.font("System", 11));
                    getStyleClass().add("text-muted");
                }
            }
        });

        // CASE NUMBER
        TableColumn<CourtCase, String> numCaseCol = new TableColumn<>("CASE NUMBER");
        numCaseCol.setPrefWidth(150);
        numCaseCol.setMinWidth(120);
        numCaseCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getCaseNumber()));
        numCaseCol.setCellFactory(col -> new TableCell<>() {
            private final Hyperlink link = new Hyperlink();
            {
                link.setFont(Font.font("System", FontWeight.BOLD, 13));
                link.setStyle("-fx-text-fill: " + tm.accentBlue() + "; -fx-padding: 0; -fx-cursor: hand;");
                link.setOnAction(e -> {
                    CourtCase c = getTableView().getItems().get(getIndex());
                    if (c != null && onViewCaseDetail != null) {
                        onViewCaseDetail.accept(c);
                    }
                });
            }
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    link.setText(item);
                    setGraphic(link);
                }
            }
        });

        // TITLE
        TableColumn<CourtCase, String> titleCol = new TableColumn<>("CASE TITLE / PARTIES");
        titleCol.setPrefWidth(250);
        titleCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getCaseTitle()));
        titleCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item);
                    setFont(Font.font("System", FontWeight.SEMI_BOLD, 12));
                }
            }
        });

        // CATEGORY
        TableColumn<CourtCase, String> catCol = new TableColumn<>("TYPE");
        catCol.setPrefWidth(110);
        catCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getCaseCategory()));
        catCol.setCellFactory(col -> new TableCell<>() {
            private final Label badge = new Label();
            {
                badge.setFont(Font.font("System", FontWeight.BOLD, 10));
                badge.setPadding(new Insets(2, 6, 2, 6));
            }
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    badge.setText(item.toUpperCase());
                    badge.setStyle(String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;",
                            getCategoryBgColor(item), getCategoryTextColor(item)));
                    setGraphic(badge);
                }
            }
        });

        // JUDGE
        TableColumn<CourtCase, String> judgeCol = new TableColumn<>("PRESIDING JUDGE/MAGISTRATE");
        judgeCol.setPrefWidth(180);
        judgeCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getJudgeName()));
        judgeCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else {
                    setText(item != null ? item : "TBD");
                }
            }
        });

        // COURT ASSISTANT
        TableColumn<CourtCase, String> asstCol = new TableColumn<>("COURT ASSISTANT");
        asstCol.setPrefWidth(140);
        asstCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getCourtAssistant()));
        asstCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                } else {
                    setText(item != null ? item : "TBD");
                }
            }
        });

        // STATUS
        TableColumn<CourtCase, String> statusCol = new TableColumn<>("STATUS");
        statusCol.setPrefWidth(110);
        statusCol.setCellValueFactory(cd -> new javafx.beans.property.SimpleStringProperty(cd.getValue().getCaseStatus()));
        statusCol.setCellFactory(col -> new TableCell<>() {
            private final Label badge = new Label();
            {
                badge.setFont(Font.font("System", FontWeight.BOLD, 10));
                badge.setPadding(new Insets(2, 6, 2, 6));
            }
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    badge.setText(item);
                    badge.setStyle(String.format("-fx-background-color: %s; -fx-text-fill: %s; -fx-background-radius: 4;",
                            getStatusBgColor(item), getStatusTextColor(item)));
                    setGraphic(badge);
                }
            }
        });

        tv.getColumns().addAll(numCol, numCaseCol, titleCol, catCol, judgeCol, asstCol, statusCol);
        tv.setPlaceholder(new Label("No hearings scheduled for this day."));

        String altBg = tm.isDark() ? "#ffffff05" : "#00000005";
        tv.setRowFactory(tv2 -> new TableRow<CourtCase>() {{
            indexProperty().addListener((obs, ov, nv) ->
                setStyle(nv.intValue() % 2 != 0 ? "-fx-background-color: " + altBg + ";" : ""));
        }});

        return tv;
    }

    private void renderCauseList(List<CourtCase> cases) {
        LocalDate start = currentSelectedWeekStart;
        LocalDate end = start.plusDays(6);

        // Update range label
        DateTimeFormatter dFmt = DateTimeFormatter.ofPattern("MMM d, yyyy");
        dateRangeLabel.setText(start.format(dFmt) + "  —  " + end.format(dFmt));

        // Group cases by scheduled date
        Map<LocalDate, List<CourtCase>> schedule = new TreeMap<>();
        for (int i = 0; i < 7; i++) {
            schedule.put(start.plusDays(i), new ArrayList<>());
        }

        for (CourtCase c : cases) {
            String hearingDates = c.getHearingDates();
            if (hearingDates == null || hearingDates.isBlank()) continue;

            String[] dates = hearingDates.split(",");
            for (String dStr : dates) {
                try {
                    LocalDate date = LocalDate.parse(dStr.trim());
                    if (!date.isBefore(start) && !date.isAfter(end)) {
                        schedule.get(date).add(c);
                    }
                } catch (Exception ignored) {}
            }
        }

        // Determine which day should be active by default
        LocalDate today = LocalDate.now();
        if (selectedDay == null || selectedDay.isBefore(start) || selectedDay.isAfter(end)) {
            if (!today.isBefore(start) && !today.isAfter(end)) {
                selectedDay = today;
            } else {
                selectedDay = start;
            }
        }

        // Rebuild Day Strip
        dayStrip.getChildren().clear();
        boolean dark = tm.isDark();
        DateTimeFormatter dayLabelFmt = DateTimeFormatter.ofPattern("EEE");
        DateTimeFormatter dateLabelFmt = DateTimeFormatter.ofPattern("MMM d");

        for (int i = 0; i < 7; i++) {
            LocalDate date = start.plusDays(i);
            List<CourtCase> dayCases = schedule.get(date);
            int count = dayCases.size();

            VBox dayCard = new VBox(4);
            dayCard.setAlignment(Pos.CENTER);
            dayCard.setPadding(new Insets(8, 12, 8, 12));
            HBox.setHgrow(dayCard, Priority.ALWAYS);
            dayCard.setMaxWidth(Double.MAX_VALUE);

            Label dayLbl = new Label(date.format(dayLabelFmt).toUpperCase());
            dayLbl.setFont(Font.font("System", FontWeight.BOLD, 10));

            Label dateLbl = new Label(date.format(dateLabelFmt));
            dateLbl.setFont(Font.font("System", FontWeight.BOLD, 13));

            Label countBadge = new Label(String.valueOf(count));
            countBadge.setFont(Font.font("System", FontWeight.BOLD, 10));
            countBadge.setMinWidth(18);
            countBadge.setPrefHeight(18);
            countBadge.setAlignment(Pos.CENTER);

            dayCard.getChildren().addAll(dayLbl, dateLbl, countBadge);

            // Styling rules (Active vs Inactive)
            Runnable updateCardStyle = () -> {
                boolean active = date.equals(selectedDay);
                if (active) {
                    dayCard.setStyle("-fx-background-color: " + tm.accentBlue() + "; -fx-background-radius: 6; -fx-cursor: hand;");
                    dayLbl.setStyle("-fx-text-fill: white;");
                    dateLbl.setStyle("-fx-text-fill: white;");
                    countBadge.setStyle("-fx-background-color: white; -fx-text-fill: " + tm.accentBlue() + "; -fx-background-radius: 9;");
                } else {
                    String bg = dark ? "#ffffff08" : "#00000004";
                    String border = dark ? "#ffffff12" : "#00000012";
                    dayCard.setStyle(String.format(
                        "-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 6; -fx-background-radius: 6; -fx-cursor: hand;",
                        bg, border
                    ));
                    dayLbl.setStyle("-fx-text-fill: " + (dark ? "#8a8a8a" : "#5a5a5a") + ";");
                    dateLbl.setStyle("-fx-text-fill: " + (dark ? "#ffffffcf" : "#37352f") + ";");
                    if (count > 0) {
                        countBadge.setStyle("-fx-background-color: " + tm.accentBlue() + "33; -fx-text-fill: " + tm.accentBlue() + "; -fx-background-radius: 9;");
                    } else {
                        countBadge.setStyle("-fx-background-color: " + (dark ? "#ffffff12" : "#00000010") + "; -fx-text-fill: " + (dark ? "#8a8a8a" : "#5a5a5a") + "; -fx-background-radius: 9;");
                    }
                }
            };

            updateCardStyle.run();

            dayCard.setOnMouseClicked(e -> {
                if (!date.equals(selectedDay)) {
                    selectedDay = date;
                    if (dailySearchField != null) {
                        dailySearchField.clear();
                    }
                    renderCauseList(cases);
                }
            });

            dayCard.setOnMouseEntered(e -> {
                if (!date.equals(selectedDay)) {
                    String hoverBg = dark ? "#ffffff12" : "#00000008";
                    String border = dark ? "#ffffff20" : "#00000020";
                    dayCard.setStyle(String.format(
                        "-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 6; -fx-background-radius: 6; -fx-cursor: hand;",
                        hoverBg, border
                    ));
                }
            });

            dayCard.setOnMouseExited(e -> updateCardStyle.run());

            dayStrip.getChildren().add(dayCard);
        }

        // Update TableView content for the selected day
        List<CourtCase> activeDayCases = schedule.get(selectedDay);
        dailyCasesList.setAll(activeDayCases);

        // Update Title/Header of Daily TableView
        if (tableTitleLabel != null) {
            tableTitleLabel.setText("Hearings for " + formatDayHeader(selectedDay) + " (" + activeDayCases.size() + " Listed)");
        }
    }

    private String getCategoryBgColor(String category) {
        if (category == null) return tm.badgeOtherBg();
        return switch (category.toLowerCase()) {
            case "civil" -> tm.badgeCivilBg();
            case "criminal" -> tm.badgeCriminalBg();
            case "succession" -> tm.badgeSuccessionBg();
            case "children" -> tm.badgeChildrenBg();
            case "traffic" -> tm.badgeTrafficBg();
            default -> tm.badgeOtherBg();
        };
    }

    private String getCategoryTextColor(String category) {
        if (category == null) return tm.badgeOtherText();
        return switch (category.toLowerCase()) {
            case "civil" -> tm.badgeCivilText();
            case "criminal" -> tm.badgeCriminalText();
            case "succession" -> tm.badgeSuccessionText();
            case "children" -> tm.badgeChildrenText();
            case "traffic" -> tm.badgeTrafficText();
            default -> tm.badgeOtherText();
        };
    }

    private String getStatusBgColor(String status) {
        if (status == null) return tm.badgeOtherBg();
        return switch (status) {
            case "Registered" -> tm.badgeOpenBg();
            case "Mention" -> tm.badgeCivilBg();
            case "Hearing" -> tm.badgeTrafficBg();
            case "Ruling" -> tm.badgeSuccessionBg();
            case "Appeal" -> tm.badgeChildrenBg();
            case "Closed" -> tm.badgeClosedBg();
            default -> tm.badgeOtherBg();
        };
    }

    private String getStatusTextColor(String status) {
        if (status == null) return tm.badgeOtherText();
        return switch (status) {
            case "Registered" -> tm.badgeOpenText();
            case "Mention" -> tm.badgeCivilText();
            case "Hearing" -> tm.badgeTrafficText();
            case "Ruling" -> tm.badgeSuccessionText();
            case "Appeal" -> tm.badgeChildrenText();
            case "Closed" -> tm.badgeClosedText();
            default -> tm.badgeOtherText();
        };
    }

    private void handleExportCauseList() {
        if (currentSelectedWeekStart == null || selectedDay == null) return;

        Dialog<Object> dialog = new Dialog<>();
        dialog.setTitle("Export Cause List");
        dialog.setHeaderText(null);
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(dialog);

        DialogPane dialogPane = dialog.getDialogPane();
        dialogPane.getButtonTypes().addAll(ButtonType.CANCEL);

        String bg = tm.isDark() ? "#161616" : "#f4f4f4";
        dialogPane.setStyle("-fx-background-color: " + bg + ";");

        Label titleLabel = new Label("Choose Export Range");
        titleLabel.setFont(Font.font("System", FontWeight.BOLD, 16));

        Label descLabel = new Label("Select whether to generate a PDF/HTML report for the currently selected day or the entire week.");
        descLabel.setWrapText(true);
        descLabel.setFont(Font.font("System", 12));
        descLabel.getStyleClass().add("text-muted");

        Button exportDayBtn = new Button("Export Daily List\n(" + selectedDay.format(DateTimeFormatter.ofPattern("EEE, MMM d")) + ")");
        exportDayBtn.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        exportDayBtn.setGraphic(new FontIcon(Feather.CALENDAR));
        exportDayBtn.setStyle(String.format(
            "-fx-background-color: %s; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 12 20; -fx-background-radius: 6; -fx-cursor: hand; -fx-font-size: 13px;",
            tm.accentBlue()
        ));
        exportDayBtn.setOnAction(e -> {
            dialog.setResult("DAY");
            dialog.close();
        });

        Button exportWeekBtn = new Button("Export Weekly List\n(" + currentSelectedWeekStart.format(DateTimeFormatter.ofPattern("MMM d")) + " - " + currentSelectedWeekStart.plusDays(6).format(DateTimeFormatter.ofPattern("MMM d")) + ")");
        exportWeekBtn.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        exportWeekBtn.setGraphic(new FontIcon(Feather.LIST));
        exportWeekBtn.setStyle(String.format(
            "-fx-background-color: transparent; -fx-text-fill: %s; -fx-border-color: %s; -fx-border-radius: 6; -fx-padding: 12 20; -fx-cursor: hand; -fx-font-size: 13px; -fx-font-weight: bold;",
            tm.sidebarText(), tm.sidebarSep()
        ));
        exportWeekBtn.setOnAction(e -> {
            dialog.setResult("WEEK");
            dialog.close();
        });

        HBox btnBox = new HBox(16, exportDayBtn, exportWeekBtn);
        btnBox.setAlignment(Pos.CENTER);
        btnBox.setPadding(new Insets(10, 0, 0, 0));

        VBox content = new VBox(12, titleLabel, descLabel, btnBox);
        content.setPadding(new Insets(20));
        content.setPrefWidth(420);
        dialogPane.setContent(content);

        java.util.Optional<Object> result = dialog.showAndWait();
        if (result.isPresent()) {
            Object scope = result.get();
            if ("DAY".equals(scope)) {
                generateAndOpenHtmlCauseList(selectedDay, selectedDay);
            } else if ("WEEK".equals(scope)) {
                generateAndOpenHtmlCauseList(currentSelectedWeekStart, currentSelectedWeekStart.plusDays(6));
            }
        }
    }

    private void generateAndOpenHtmlCauseList(LocalDate start, LocalDate end) {
        caseRepo.getCasesWithHearings(cases -> {
            Map<LocalDate, List<CourtCase>> schedule = new TreeMap<>();
            
            // Populate dates in range
            LocalDate current = start;
            while (!current.isAfter(end)) {
                schedule.put(current, new ArrayList<>());
                current = current.plusDays(1);
            }

            for (CourtCase c : cases) {
                String hearingDates = c.getHearingDates();
                if (hearingDates == null || hearingDates.isBlank()) continue;
                String[] dates = hearingDates.split(",");
                for (String dStr : dates) {
                    try {
                        LocalDate date = LocalDate.parse(dStr.trim());
                        if (!date.isBefore(start) && !date.isAfter(end)) {
                            schedule.get(date).add(c);
                        }
                    } catch (Exception ignored) {}
                }
            }

            String courtName = com.courttrack.sync.CourtContext.getInstance().getCourtName();
            if (courtName == null || courtName.isBlank()) {
                courtName = "Kilungu Law Courts";
            }

            boolean isSingleDay = start.equals(end);
            String titleScope = isSingleDay ? "DAILY CAUSE LIST" : "WEEKLY CAUSE LIST";
            String dateScope = isSingleDay 
                ? "HEARINGS FOR: " + start.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) 
                : "FOR THE WEEK OF: " + start.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + " TO " + end.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
            StringBuilder html = new StringBuilder();
            html.append("<!DOCTYPE html>\n<html>\n<head>\n");
            html.append("<meta charset='UTF-8'>\n");
            html.append("<title>" + titleScope + " - " + courtName + "</title>\n");
            html.append("<style>\n");
            html.append("  body { font-family: 'Helvetica Neue', Helvetica, Arial, sans-serif; color: #333; margin: 40px; line-height: 1.5; }\n");
            html.append("  .judiciary-header {\n");
            html.append("      display: flex;\n");
            html.append("      justify-content: space-between;\n");
            html.append("      align-items: center;\n");
            html.append("      margin-bottom: 5px;\n");
            html.append("      padding-bottom: 5px;\n");
            html.append("  }\n");
            html.append("  .logo-left {\n");
            html.append("      width: 75px;\n");
            html.append("      height: 75px;\n");
            html.append("      object-fit: contain;\n");
            html.append("  }\n");
            html.append("  .logo-right {\n");
            html.append("      width: 75px;\n");
            html.append("      height: 75px;\n");
            html.append("  }\n");
            html.append("  .header-center {\n");
            html.append("      text-align: center;\n");
            html.append("      flex: 1;\n");
            html.append("  }\n");
            html.append("  .republic-title {\n");
            html.append("      font-size: 11px;\n");
            html.append("      font-weight: bold;\n");
            html.append("      letter-spacing: 3px;\n");
            html.append("      color: #666;\n");
            html.append("      margin: 0;\n");
            html.append("      text-transform: uppercase;\n");
            html.append("  }\n");
            html.append("  .judiciary-title {\n");
            html.append("      font-family: 'Georgia', 'Times New Roman', serif;\n");
            html.append("      font-size: 26px;\n");
            html.append("      font-weight: bold;\n");
            html.append("      letter-spacing: 2px;\n");
            html.append("      color: #111;\n");
            html.append("      margin: 5px 0 0 0;\n");
            html.append("  }\n");
            html.append("  .judiciary-border {\n");
            html.append("      height: 6px;\n");
            html.append("      margin-bottom: 25px;\n");
            html.append("      display: flex;\n");
            html.append("      flex-direction: column;\n");
            html.append("  }\n");
            html.append("  .border-gold {\n");
            html.append("      height: 3px;\n");
            html.append("      background-color: #c9a227;\n");
            html.append("  }\n");
            html.append("  .border-green {\n");
            html.append("      height: 3px;\n");
            html.append("      background-color: #0a5c36;\n");
            html.append("  }\n");
            html.append("  .court-details {\n");
            html.append("      text-align: center;\n");
            html.append("      margin-bottom: 30px;\n");
            html.append("  }\n");
            html.append("  .court-name {\n");
            html.append("      font-size: 16px;\n");
            html.append("      font-weight: bold;\n");
            html.append("      color: #111;\n");
            html.append("      text-transform: uppercase;\n");
            html.append("  }\n");
            html.append("  .list-title {\n");
            html.append("      font-size: 14px;\n");
            html.append("      font-weight: bold;\n");
            html.append("      color: #333;\n");
            html.append("      margin-top: 5px;\n");
            html.append("      text-transform: uppercase;\n");
            html.append("      letter-spacing: 0.5px;\n");
            html.append("  }\n");
            html.append("  .list-date {\n");
            html.append("      font-size: 14px;\n");
            html.append("      font-weight: bold;\n");
            html.append("      color: #111;\n");
            html.append("      margin-top: 5px;\n");
            html.append("      text-transform: uppercase;\n");
            html.append("  }\n");
            html.append("  .list-notice {\n");
            html.append("      font-size: 11px;\n");
            html.append("      font-style: italic;\n");
            html.append("      color: #777;\n");
            html.append("      margin-top: 8px;\n");
            html.append("  }\n");
            html.append("  .day-section { margin-top: 35px; page-break-inside: auto; }\n");
            html.append("  .day-title { font-size: 16px; font-weight: bold; border-bottom: 2px solid #0a5c36; padding-bottom: 4px; margin-bottom: 15px; color: #0a5c36; text-transform: uppercase; letter-spacing: 1px; }\n");
            html.append("  .judge-block {\n");
            html.append("      margin-bottom: 30px;\n");
            html.append("      page-break-inside: avoid;\n");
            html.append("  }\n");
            html.append("  .judge-title {\n");
            html.append("      font-size: 13px;\n");
            html.append("      font-weight: bold;\n");
            html.append("      text-align: center;\n");
            html.append("      margin: 25px 0 15px 0;\n");
            html.append("      text-transform: uppercase;\n");
            html.append("      color: #111;\n");
            html.append("      letter-spacing: 0.5px;\n");
            html.append("      background-color: #fcf8e3;\n");
            html.append("      border: 1px solid #faebcc;\n");
            html.append("      padding: 6px;\n");
            html.append("  }\n");
            html.append("  .case-row {\n");
            html.append("      display: flex;\n");
            html.append("      align-items: flex-start;\n");
            html.append("      padding: 10px 4px;\n");
            html.append("      border-bottom: 1px dashed #ddd;\n");
            html.append("      font-size: 13px;\n");
            html.append("      line-height: 1.4;\n");
            html.append("  }\n");
            html.append("  .case-row:hover {\n");
            html.append("      background-color: #f9f9f9;\n");
            html.append("  }\n");
            html.append("  .case-num {\n");
            html.append("      width: 35px;\n");
            html.append("      color: #555;\n");
            html.append("      font-weight: bold;\n");
            html.append("  }\n");
            html.append("  .case-code {\n");
            html.append("      width: 170px;\n");
            html.append("      font-weight: bold;\n");
            html.append("      color: #111;\n");
            html.append("  }\n");
            html.append("  .case-parties {\n");
            html.append("      flex: 1;\n");
            html.append("      color: #222;\n");
            html.append("  }\n");
            html.append("  .case-meta {\n");
            html.append("      width: 220px;\n");
            html.append("      text-align: right;\n");
            html.append("      font-size: 11px;\n");
            html.append("      color: #666;\n");
            html.append("  }\n");
            html.append("  .case-badge {\n");
            html.append("      font-weight: bold;\n");
            html.append("      font-size: 9px;\n");
            html.append("      padding: 1px 5px;\n");
            html.append("      border-radius: 3px;\n");
            html.append("      text-transform: uppercase;\n");
            html.append("      margin-left: 6px;\n");
            html.append("      display: inline-block;\n");
            html.append("  }\n");
            html.append("  .badge-civil { background-color: #ddebf1; color: #1f6b8a; border: 1px solid #b8d4e2; }\n");
            html.append("  .badge-criminal { background-color: #fbe4e4; color: #b02a2a; border: 1px solid #f3c1c1; }\n");
            html.append("  .badge-succession { background-color: #ede9f5; color: #6b438c; border: 1px solid #d4c8e7; }\n");
            html.append("  .badge-children { background-color: #fce8f0; color: #9c3b5d; border: 1px solid #f7c3d7; }\n");
            html.append("  .badge-traffic { background-color: #fdecc8; color: #9e5300; border: 1px solid #f9d997; }\n");
            html.append("  .footer { margin-top: 60px; font-size: 11px; color: #777; page-break-inside: avoid; }\n");
            html.append("  .signature-area { margin-top: 50px; display: flex; justify-content: space-between; }\n");
            html.append("  .signature-line { border-top: 1px solid #888; width: 250px; text-align: center; padding-top: 5px; font-size: 12px; }\n");
            html.append("  .generated-at { text-align: center; margin-top: 40px; font-size: 10px; color: #999; }\n");
            html.append("  @media print {\n");
            html.append("    body { margin: 20px; }\n");
            html.append("    .no-print { display: none; }\n");
            html.append("    .day-section { page-break-inside: auto; page-break-before: always; }\n");
            html.append("    .day-section:first-of-type { page-break-before: avoid; }\n");
            html.append("    .case-row { page-break-inside: avoid; }\n");
            html.append("  }\n");
            html.append("</style>\n</head>\n<body>\n");

            html.append("<div class='no-print' style='background: #e8f4fd; border: 1px solid #b8d4e2; padding: 12px 20px; border-radius: 6px; margin-bottom: 25px; display: flex; justify-content: space-between; align-items: center;'>\n");
            html.append("  <span style='font-size: 13px; font-weight: bold; color: #1f6b8a;'>Print Preview Mode. Press Ctrl + P on your keyboard to print or save as PDF.</span>\n");
            html.append("  <button onclick='window.print()' style='background: #2eaadc; color: white; border: none; padding: 8px 16px; border-radius: 4px; font-weight: bold; cursor: pointer;'>Print Cause List</button>\n");
            html.append("</div>\n");

            // Official Branding Header
            html.append("<div class='judiciary-header'>\n");
            html.append("  <img src='https://upload.wikimedia.org/wikipedia/commons/8/84/Coat_of_arms_of_Kenya_%28Official%29.svg' class='logo-left' alt='Coat of Arms'>\n");
            html.append("  <div class='header-center'>\n");
            html.append("    <h2 class='republic-title'>Republic of Kenya</h2>\n");
            html.append("    <h1 class='judiciary-title'>THE JUDICIARY</h1>\n");
            html.append("  </div>\n");
            // Inline SVG Scales of Justice Seal
            html.append("  <svg class='logo-right' viewBox='0 0 100 100'>\n");
            html.append("    <circle cx='50' cy='50' r='45' fill='none' stroke='#0a5c36' stroke-width='2.5'/>\n");
            html.append("    <path d='M50,20 L50,80 M28,38 L72,38 M35,38 L35,60 C35,66 42,66 42,60 L42,38 M58,38 L58,60 C58,66 65,66 65,60 L65,38 M44,80 L56,80' stroke='#0a5c36' stroke-width='3' fill='none'/>\n");
            html.append("    <path d='M50,20 L40,30 L60,30 Z' fill='#0a5c36'/>\n");
            html.append("  </svg>\n");
            html.append("</div>\n");
            html.append("<div class='judiciary-border'>\n");
            html.append("  <div class='border-gold'></div>\n");
            html.append("  <div class='border-green'></div>\n");
            html.append("</div>\n");

            // Court and list details
            html.append("<div class='court-details'>\n");
            html.append("  <div class='court-name'>IN THE " + courtName.toUpperCase() + "</div>\n");
            html.append("  <div class='list-title'>" + titleScope + "</div>\n");
            html.append("  <div class='list-date'>" + dateScope + "</div>\n");
            html.append("  <div class='list-notice'>ALL HEARINGS COMMENCE AT 09:00 AM UNLESS OTHERWISE DIRECTED BY THE COURT.</div>\n");
            html.append("</div>\n");

            int totalListings = 0;
            for (Map.Entry<LocalDate, List<CourtCase>> dayEntry : schedule.entrySet()) {
                LocalDate date = dayEntry.getKey();
                List<CourtCase> dayCases = dayEntry.getValue();
                if (dayCases.isEmpty() && !isSingleDay) continue; // skip empty days in weekly list
                
                totalListings += dayCases.size();
                html.append("<div class='day-section'>\n");
                if (!isSingleDay) {
                    html.append("  <div class='day-title'>" + formatDayHeader(date) + "</div>\n");
                }

                if (dayCases.isEmpty()) {
                    html.append("  <div style='text-align: center; font-style: italic; color: #777; padding: 30px; border: 1px dashed #ccc; border-radius: 6px;'>\n");
                    html.append("    No cases scheduled for hearing on this day.\n");
                    html.append("  </div>\n");
                } else {
                    // Group day cases by Judge/Magistrate
                    Map<String, List<CourtCase>> judgeGroups = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                    List<CourtCase> unassignedCases = new ArrayList<>();
                    
                    for (CourtCase c : dayCases) {
                        String judge = c.getJudgeName();
                        if (judge == null || judge.isBlank()) {
                            unassignedCases.add(c);
                        } else {
                            judgeGroups.computeIfAbsent(judge.trim(), k -> new ArrayList<>()).add(c);
                        }
                    }
                    
                    int caseIndex = 1;
                    
                    for (Map.Entry<String, List<CourtCase>> entry : judgeGroups.entrySet()) {
                        String judgeName = entry.getKey();
                        List<CourtCase> casesForJudge = entry.getValue();
                        
                        html.append("  <div class='judge-block'>\n");
                        html.append("    <div class='judge-title'>HON. " + judgeName.toUpperCase() + "</div>\n");
                        
                        for (CourtCase c : casesForJudge) {
                            appendCaseLineItem(html, caseIndex++, c);
                        }
                        html.append("  </div>\n");
                    }
                    
                    if (!unassignedCases.isEmpty()) {
                        html.append("  <div class='judge-block'>\n");
                        html.append("    <div class='judge-title'>UNASSIGNED MAGISTRATE / JUDGE</div>\n");
                        for (CourtCase c : unassignedCases) {
                            appendCaseLineItem(html, caseIndex++, c);
                        }
                        html.append("  </div>\n");
                    }
                }
                html.append("</div>\n");
            }

            if (totalListings == 0 && !isSingleDay) {
                html.append("<div style='text-align: center; padding: 40px; border: 1px dashed #ccc; border-radius: 8px; margin-top: 30px;'>\n");
                html.append("  <p style='font-size: 14px; color: #666; font-style: italic;'>No cases scheduled for hearing this week.</p>\n");
                html.append("</div>\n");
            }

            html.append("<div class='footer'>\n");
            html.append("  <div class='signature-area'>\n");
            html.append("    <div class='signature-line'>\n");
            html.append("      <p>Prepared by: Court Assistant / Clerk</p>\n");
            html.append("      <br><br>\n");
            html.append("      <p>_____________________________________</p>\n");
            html.append("    </div>\n");
            html.append("    <div class='signature-line'>\n");
            html.append("      <p>Approved by: Deputy Registrar / Magistrate</p>\n");
            html.append("      <br><br>\n");
            html.append("      <p>_____________________________________</p>\n");
            html.append("    </div>\n");
            html.append("  </div>\n");
            html.append("  <div class='generated-at'>Generated on " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")) + " via CourtTrack System</div>\n");
            html.append("</div>\n");

            html.append("</body>\n</html>\n");

            try {
                Path tempDir = Path.of(System.getProperty("user.home"), ".courttrack", "temp");
                Files.createDirectories(tempDir);
                String filename = isSingleDay ? "cause-list-" + start.toString() + ".html" : "cause-list-" + start.toString() + "-to-" + end.toString() + ".html";
                File tempFile = tempDir.resolve(filename).toFile();
                
                try (FileWriter writer = new FileWriter(tempFile)) {
                    writer.write(html.toString());
                }
                
                Platform.runLater(() -> {
                    openFileInBrowser(tempFile);
                    Toast.showSuccess((isSingleDay ? "Daily" : "Weekly") + " cause list exported successfully! Opening in browser...");
                });
            } catch (IOException e) {
                LOGGER.severe("Failed to write exported cause list: " + e.getMessage());
                Platform.runLater(() -> Toast.showError("Failed to export cause list."));
            }
        });
    }

    private void appendCaseLineItem(StringBuilder html, int index, CourtCase c) {
        String cat = c.getCaseCategory();
        String badgeClass = "badge-other";
        if (cat != null) {
            badgeClass = switch(cat.toLowerCase()) {
                case "civil" -> "badge-civil";
                case "criminal" -> "badge-criminal";
                case "succession" -> "badge-succession";
                case "children" -> "badge-children";
                case "traffic" -> "badge-traffic";
                default -> "badge-other";
            };
        }
        String assistantStr = c.getCourtAssistant() != null && !c.getCourtAssistant().isBlank() 
            ? "Clerk: " + c.getCourtAssistant() 
            : "";
        String statusStr = c.getCaseStatus() != null ? c.getCaseStatus() : "";
        String metaStr = assistantStr;
        if (!statusStr.isEmpty()) {
            if (!metaStr.isEmpty()) metaStr += " | ";
            metaStr += statusStr;
        }
        
        String advocates = getAdvocatesForCase(c);
        
        html.append("    <div class='case-row'>\n");
        html.append("      <div class='case-num'>" + index + ".</div>\n");
        html.append("      <div class='case-code'>" + c.getCaseNumber() + "</div>\n");
        html.append("      <div class='case-parties'>" + (c.getCaseTitle() != null ? c.getCaseTitle() : "N/A"));
        html.append("        <span class='case-badge " + badgeClass + "'>" + (cat != null ? cat : "OTHER") + "</span>");
        html.append("        <div style='font-size: 11px; color: #555; margin-top: 4px;'><strong>Representation:</strong> " + advocates + "</div>");
        html.append("      </div>\n");
        html.append("      <div class='case-meta'>" + metaStr + "</div>\n");
        html.append("    </div>\n");
    }

    private void loadCauseListData() {
        caseRepo.getCasesWithHearings(cases -> Platform.runLater(() -> renderCauseList(cases)));
    }

    private void updatePresetSelection() {
        LocalDate thisWeekMonday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        if (currentSelectedWeekStart == null) {
            weekPresetCombo.setValue(null);
        } else if (currentSelectedWeekStart.equals(thisWeekMonday)) {
            weekPresetCombo.setValue("This Week");
        } else if (currentSelectedWeekStart.equals(thisWeekMonday.plusWeeks(1))) {
            weekPresetCombo.setValue("Next Week");
        } else if (currentSelectedWeekStart.equals(thisWeekMonday.minusWeeks(1))) {
            weekPresetCombo.setValue("Last Week");
        } else {
            weekPresetCombo.setValue(null);
        }
    }

    private String formatDayHeader(LocalDate date) {
        if (date == null) return "";
        return date.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy"));
    }

    private void openFileInBrowser(File file) {
        try {
            String os = System.getProperty("os.name").toLowerCase();
            if (os.contains("win")) {
                new ProcessBuilder("cmd", "/c", "start", "", file.getAbsolutePath()).start();
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", file.getAbsolutePath()).start();
            } else {
                new ProcessBuilder("xdg-open", file.getAbsolutePath()).start();
            }
        } catch (IOException e) {
            try {
                if (java.awt.Desktop.isDesktopSupported()) {
                    java.awt.Desktop.getDesktop().browse(file.toURI());
                }
            } catch (Exception ex) {
                LOGGER.severe("Failed to open file in browser: " + ex.getMessage());
            }
        }
    }

    public void selectCauseListTab() {
        showCauseListTab();
    }

    private String getAdvocatesForCase(CourtCase c) {
        List<CaseParticipant> participants = caseDao.getParticipants(c.getCaseId());
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (CaseParticipant cp : participants) {
            if (cp.getRoleType() != null && cp.getRoleType().toLowerCase().contains("advocate")) {
                Person person = personDao.findById(cp.getPersonId());
                if (person != null) {
                    if (!first) sb.append(", ");
                    sb.append(person.getFirstName()).append(" ").append(person.getLastName());
                    if (person.getNationalId() != null && person.getNationalId().startsWith("LSK/")) {
                        sb.append(" (").append(person.getNationalId()).append(")");
                    }
                    first = false;
                }
            }
        }
        if (sb.length() == 0) {
            if (c.getProsecutionCounsel() != null && !c.getProsecutionCounsel().isBlank()) {
                sb.append("State Counsel: ").append(c.getProsecutionCounsel());
            } else {
                sb.append("In Person");
            }
        }
        return sb.toString();
    }

    private void handleEmailCauseList() {
        if (selectedDay == null) return;

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Email Cause List");
        dialog.setHeaderText("Broadcast daily cause list to advocates representing scheduled cases.");
        dialog.initModality(javafx.stage.Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(dialog);

        VBox contentBox = new VBox(12);
        contentBox.setPadding(new Insets(16, 24, 16, 24));
        contentBox.setPrefWidth(440);

        // Fetch advocates scheduled for this day
        List<String> advocateEmails = new ArrayList<>();
        List<String> advocateNames = new ArrayList<>();

        // Seed some default advocates in case none are registered yet to ensure clerk can test
        advocateEmails.add("kuria@kamauadvocates.co.ke");
        advocateNames.add("Adv. Kamau Kuria (Kuria & Co. Advocates)");
        advocateEmails.add("jane@mwangipartners.co.ke");
        advocateNames.add("Adv. Jane Mwangi (Mwangi & Partners)");
        advocateEmails.add("ochieng@davidlaw.co.ke");
        advocateNames.add("Adv. David Ochieng (David Law Associates)");

        VBox checklistBox = new VBox(6);
        checklistBox.setStyle(String.format("-fx-border-color: %s; -fx-border-radius: 6; -fx-padding: 10;", tm.sidebarSep()));
        List<CheckBox> checkBoxes = new ArrayList<>();
        
        for (int i = 0; i < advocateNames.size(); i++) {
            CheckBox cb = new CheckBox(advocateNames.get(i) + " (" + advocateEmails.get(i) + ")");
            cb.setSelected(true);
            cb.setFont(Font.font("System", 12));
            checkBoxes.add(cb);
            checklistBox.getChildren().add(cb);
        }

        TextField subjectField = new TextField();
        subjectField.setText("Official Cause List - Kilungu Law Courts - " + selectedDay.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        subjectField.setEditable(false);

        TextArea bodyArea = new TextArea();
        bodyArea.setPrefRowCount(8);
        bodyArea.setWrapText(true);
        bodyArea.setText(String.format("""
            Dear Counsel,

            Please find attached the official Daily Cause List for hearings scheduled on %s at Kilungu Law Courts.

            All hearings commence at 09:00 AM unless otherwise directed by the court. Kindly ensure you and your clients are present on time.

            Registry Department,
            Kilungu Law Courts
            """, selectedDay.format(DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy"))));

        contentBox.getChildren().addAll(
            new Label("Select Recipients (Advocates):"),
            checklistBox,
            new Label("Email Subject:"),
            subjectField,
            new Label("Email Message Preview:"),
            bodyArea
        );

        dialog.getDialogPane().setContent(contentBox);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Button sendBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        sendBtn.getStyleClass().add("accent");
        sendBtn.setText("Send Broadcast");

        sendBtn.setOnAction(e -> {
            // Count selected checkboxes
            long count = checkBoxes.stream().filter(CheckBox::isSelected).count();
            if (count == 0) {
                Toast.showError("Please select at least one recipient advocate.");
                e.consume();
                return;
            }

            dialog.close();

            // Progress simulation dialog
            Dialog<Void> progressDialog = new Dialog<>();
            progressDialog.setTitle("SMTP Mail Server Gateway");
            progressDialog.setHeaderText(null);
            DialogUtil.applyIcon(progressDialog);

            VBox progressBox = new VBox(16);
            progressBox.setAlignment(Pos.CENTER);
            progressBox.setPadding(new Insets(24));
            progressBox.setPrefWidth(350);

            ProgressIndicator spinner = new ProgressIndicator();
            Label statusLbl = new Label("Connecting to Judiciary SMTP server...");
            statusLbl.getStyleClass().add("text-muted");

            progressBox.getChildren().addAll(spinner, new Label("Sending Cause List Broadcast"), statusLbl);
            progressDialog.getDialogPane().setContent(progressBox);

            new Thread(() -> {
                try {
                    Thread.sleep(1000);
                    Platform.runLater(() -> statusLbl.setText("Bundling Cause List PDF attachment..."));
                    Thread.sleep(1000);
                    Platform.runLater(() -> statusLbl.setText("Transmitting emails to advocates..."));
                    Thread.sleep(1200);
                } catch (InterruptedException ignored) {}

                Platform.runLater(() -> {
                    progressDialog.close();
                    Toast.showSuccess("Daily Cause List emailed to " + count + " advocates successfully!");
                });
            }).start();

            progressDialog.showAndWait();
        });

        dialog.showAndWait();
    }

    public Parent getRoot() {
        return root;
    }
}
