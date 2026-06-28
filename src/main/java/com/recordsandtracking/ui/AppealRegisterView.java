package com.recordsandtracking.ui;

import com.recordsandtracking.model.AppealRecord;
import com.recordsandtracking.model.CourtCase;
import com.recordsandtracking.repository.AppealRepository;
import com.recordsandtracking.repository.CaseRepository;
import com.recordsandtracking.util.DialogUtil;

import javafx.application.Platform;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Modality;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

public class AppealRegisterView {
    private final VBox root;
    private final AppealRepository appealRepo = AppealRepository.getInstance();
    private final ThemeManager tm = ThemeManager.getInstance();
    private final Consumer<CourtCase> onViewCase;

    private TableView<AppealRecord> table;
    private ObservableList<AppealRecord> appealList;
    private TextField searchField;
    private ComboBox<String> outcomeFilter;

    // Stat card values
    private Label totalActiveLabel;
    private Label awaitingCompilationLabel;
    private Label awaitingHcResponseLabel;
    private Label determinedLabel;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("MMM dd, yyyy");

    public AppealRegisterView(Consumer<CourtCase> onViewCase) {
        this.onViewCase = onViewCase;
        root = new VBox(0);
        root.setPadding(new Insets(24, 40, 24, 40));
        root.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        buildUI();
        refresh();
    }

    public void refresh() {
        loadDataAsync();
    }

    private void loadDataAsync() {
        new Thread(() -> {
            appealRepo.getAll(list -> Platform.runLater(() -> {
                // Apply UI filters in memory
                String query = searchField.getText();
                String filterOutcome = outcomeFilter.getValue();

                List<AppealRecord> filtered = new ArrayList<>();
                int totalActive = 0;
                int awaitingCompilation = 0;
                int awaitingHcResponse = 0;
                int determined = 0;

                for (AppealRecord ar : list) {
                    // Compute stats from all records
                    if ("Pending".equals(ar.getAppealOutcome())) {
                        totalActive++;
                        if (ar.getRecordsRequestedDate() != null && ar.getRecordCompiledDate() == null) {
                            awaitingCompilation++;
                        }
                        if (ar.getRecordSentToHcDate() != null && ar.getProceedingsReturnedDate() == null) {
                            awaitingHcResponse++;
                        }
                    } else {
                        determined++;
                    }

                    // Apply filters
                    boolean matchesQuery = query == null || query.isBlank()
                            || (ar.getCaseNumber() != null && ar.getCaseNumber().toLowerCase().contains(query.toLowerCase()))
                            || (ar.getCaseTitle() != null && ar.getCaseTitle().toLowerCase().contains(query.toLowerCase()))
                            || (ar.getAccusedName() != null && ar.getAccusedName().toLowerCase().contains(query.toLowerCase()))
                            || (ar.getAppealCaseNumber() != null && ar.getAppealCaseNumber().toLowerCase().contains(query.toLowerCase()));

                    boolean matchesOutcome = "All".equals(filterOutcome)
                            || ("Pending".equals(filterOutcome) && "Pending".equals(ar.getAppealOutcome()))
                            || ("Determined".equals(filterOutcome) && !"Pending".equals(ar.getAppealOutcome()));

                    if (matchesQuery && matchesOutcome) {
                        filtered.add(ar);
                    }
                }

                appealList.setAll(filtered);
                totalActiveLabel.setText(String.valueOf(totalActive));
                awaitingCompilationLabel.setText(String.valueOf(awaitingCompilation));
                awaitingHcResponseLabel.setText(String.valueOf(awaitingHcResponse));
                determinedLabel.setText(String.valueOf(determined));
            }));
        }).start();
    }

    private void buildUI() {
        boolean dark = tm.isDark();
        String cardBg = tm.cardBg();
        String cardBorder = tm.cardBorder();
        String cardStyle = "-fx-background-color: " + cardBg + "; -fx-border-color: " + cardBorder +
                "; -fx-border-radius: 8; -fx-background-radius: 8;";

        // ── Header row ─────────────────────────────────────────────────────────
        Label pageTitle = new Label("Appeal Register");
        pageTitle.setFont(Font.font("System", FontWeight.BOLD, 40));

        Label pageSubtitle = new Label("Track case lifecycle, High Court requests, and physical file locations.");
        pageSubtitle.getStyleClass().add("text-muted");
        pageSubtitle.setFont(Font.font("System", 14));

        VBox titleBox = new VBox(4, pageTitle, pageSubtitle);
        VBox.setMargin(titleBox, new Insets(0, 0, 16, 0));

        // ── Stats row ──────────────────────────────────────────────────────────
        totalActiveLabel = new Label("0");
        awaitingCompilationLabel = new Label("0");
        awaitingHcResponseLabel = new Label("0");
        determinedLabel = new Label("0");

        HBox statsRow = new HBox(14,
                makeStatCard("ACTIVE ON APPEAL", totalActiveLabel, Feather.BOOK_OPEN, tm.accentPurple()),
                makeStatCard("AWAITING COMPILATION", awaitingCompilationLabel, Feather.CLOCK, tm.accentOrange()),
                makeStatCard("AWAITING HC RESPONSE", awaitingHcResponseLabel, Feather.ALERT_CIRCLE, tm.accentBlue()),
                makeStatCard("DETERMINED", determinedLabel, Feather.CHECK_CIRCLE, tm.accentGreen())
        );
        VBox.setMargin(statsRow, new Insets(0, 0, 16, 0));

        // ── Search & Filter row ────────────────────────────────────────────────
        FontIcon searchIcon = new FontIcon(Feather.SEARCH);
        searchIcon.setIconSize(15);
        searchIcon.getStyleClass().add("text-muted");

        searchField = new TextField();
        searchField.setPromptText("Search by case number, title, accused, or HC appeal number...");
        searchField.setStyle("-fx-padding: 10 12 10 38; -fx-background-color: transparent; -fx-border-color: transparent;");
        searchField.textProperty().addListener((obs, o, n) -> loadDataAsync());
        HBox.setHgrow(searchField, Priority.ALWAYS);

        StackPane searchStack = new StackPane(searchField, searchIcon);
        StackPane.setAlignment(searchIcon, Pos.CENTER_LEFT);
        StackPane.setMargin(searchIcon, new Insets(0, 0, 0, 12));
        HBox.setHgrow(searchStack, Priority.ALWAYS);
        searchStack.setStyle(
                "-fx-background-color: " + (dark ? "#ffffff08" : "#ffffff") + ";" +
                "-fx-border-color: " + cardBorder + ";" +
                "-fx-border-radius: 6; -fx-background-radius: 6;"
        );

        outcomeFilter = new ComboBox<>(FXCollections.observableArrayList("All", "Pending", "Determined"));
        outcomeFilter.setValue("All");
        outcomeFilter.setPrefWidth(150);
        outcomeFilter.setOnAction(e -> loadDataAsync());

        HBox filterRow = new HBox(12, searchStack, outcomeFilter);
        filterRow.setAlignment(Pos.CENTER_LEFT);
        filterRow.setPadding(new Insets(10, 16, 10, 16));

        // ── Table ─────────────────────────────────────────────────────────────
        table = createTable();
        appealList = FXCollections.observableArrayList();
        table.setItems(appealList);
        table.setStyle("-fx-border-color: transparent;");
        VBox.setVgrow(table, Priority.ALWAYS);

        VBox tableContainer = new VBox(0, filterRow, table);
        tableContainer.setStyle(cardStyle);
        VBox.setVgrow(tableContainer, Priority.ALWAYS);

        root.getChildren().addAll(titleBox, statsRow, tableContainer);
    }

    private VBox makeStatCard(String labelText, Label valueLabel, Feather icon, String color) {
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(15);
        fi.setIconColor(Color.web(color));

        Label lbl = new Label(labelText);
        lbl.setFont(Font.font("System", FontWeight.BOLD, 10));
        lbl.getStyleClass().add("text-muted");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox topRow = new HBox(lbl, spacer, fi);
        topRow.setAlignment(Pos.CENTER_LEFT);

        valueLabel.setFont(Font.font("System", FontWeight.BOLD, 26));

        VBox card = new VBox(10, topRow, valueLabel);
        card.setPadding(new Insets(12, 16, 12, 16));
        card.setStyle(String.format(
                "-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 8; -fx-background-radius: 8;",
                tm.cardBg(), tm.cardBorder()));
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    @SuppressWarnings("unchecked")
    private TableView<AppealRecord> createTable() {
        TableView<AppealRecord> tv = new TableView<>();
        tv.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<AppealRecord, String> caseNumCol = new TableColumn<>("CASE NUMBER");
        caseNumCol.setPrefWidth(120);
        caseNumCol.setCellValueFactory(cd -> new SimpleStringProperty(
                cd.getValue().getCaseNumber() != null ? cd.getValue().getCaseNumber() : ""));
        caseNumCol.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); } else {
                    setText(item);
                    setFont(Font.font("System", FontWeight.BOLD, 13));
                }
            }
        });

        TableColumn<AppealRecord, String> titleCol = new TableColumn<>("TITLE / ACCUSED");
        titleCol.setPrefWidth(220);
        titleCol.setCellValueFactory(cd -> {
            String title = cd.getValue().getCaseTitle();
            if (title == null || title.isBlank()) {
                title = "Accused: " + (cd.getValue().getAccusedName() != null ? cd.getValue().getAccusedName() : "Unknown");
            }
            return new SimpleStringProperty(title);
        });

        TableColumn<AppealRecord, String> judgmentCol = new TableColumn<>("JUDGMENT DATE");
        judgmentCol.setPrefWidth(120);
        judgmentCol.setCellValueFactory(cd -> new SimpleStringProperty(
                cd.getValue().getJudgmentDate() != null ? cd.getValue().getJudgmentDate().format(DATE_FMT) : "—"));

        TableColumn<AppealRecord, String> stepCol = new TableColumn<>("CURRENT STEP");
        stepCol.setPrefWidth(180);
        stepCol.setCellValueFactory(cd -> new SimpleStringProperty(computeCurrentStep(cd.getValue())));
        stepCol.setCellFactory(col -> new TableCell<>() {
            private final Label badge = new Label();
            { badge.setPadding(new Insets(3, 8, 3, 8)); badge.setFont(Font.font("System", 11)); }
            @Override protected void updateItem(String step, boolean empty) {
                super.updateItem(step, empty);
                setText(null);
                if (empty || step == null) { setGraphic(null); return; }
                badge.setText(step);
                badge.setStyle(stepBadgeStyle(step));
                setGraphic(badge);
            }
        });

        TableColumn<AppealRecord, String> locationCol = new TableColumn<>("FILE LOCATION");
        locationCol.setPrefWidth(130);
        locationCol.setCellValueFactory(cd -> new SimpleStringProperty(
                cd.getValue().getCurrentFileLocation() != null ? cd.getValue().getCurrentFileLocation() : "—"));

        TableColumn<AppealRecord, Void> actionsCol = new TableColumn<>("ACTIONS");
        actionsCol.setPrefWidth(110);
        actionsCol.setSortable(false);
        actionsCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = iconBtn(Feather.EYE, "View original case", tm.accentBlue());
            private final Button editBtn = iconBtn(Feather.EDIT_2, "Edit appeal timeline", tm.accentGreen());
            private final HBox box = new HBox(2, viewBtn, editBtn);
            {
                box.setAlignment(Pos.CENTER_LEFT);
                viewBtn.setOnAction(e -> {
                    AppealRecord ar = getTableView().getItems().get(getIndex());
                    CaseRepository.getInstance().getById(ar.getCaseId(), cc -> {
                        if (cc != null) Platform.runLater(() -> onViewCase.accept(cc));
                    });
                });
                editBtn.setOnAction(e -> handleEdit(getTableView().getItems().get(getIndex())));
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : box);
            }
        });

        tv.getColumns().addAll(caseNumCol, titleCol, judgmentCol, stepCol, locationCol, actionsCol);
        tv.setPlaceholder(new Label("No cases on appeal found"));
        String altBg = tm.isDark() ? "#ffffff05" : "#00000005";
        tv.setRowFactory(tv2 -> new TableRow<AppealRecord>() {{
            indexProperty().addListener((obs, ov, nv) ->
                    setStyle(nv.intValue() % 2 != 0 ? "-fx-background-color: " + altBg + ";" : ""));
        }});
        return tv;
    }

    private Button iconBtn(Feather icon, String tooltip, String color) {
        FontIcon fi = new FontIcon(icon);
        fi.setIconSize(16);
        fi.setIconColor(Color.web(color));
        Button btn = new Button();
        btn.setGraphic(fi);
        btn.setTooltip(new Tooltip(tooltip));
        btn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 4 8; -fx-background-radius: 4;");
        btn.setOnMouseEntered(e -> btn.setStyle(String.format(
                "-fx-background-color: %s18; -fx-cursor: hand; -fx-padding: 4 8; -fx-background-radius: 4;", color)));
        btn.setOnMouseExited(e -> btn.setStyle(
                "-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 4 8; -fx-background-radius: 4;"));
        return btn;
    }

    private String computeCurrentStep(AppealRecord ar) {
        if (ar.getAppealDeterminationDate() != null) {
            return "Determined: " + ar.getAppealOutcome();
        }
        if (ar.getProceedingsReturnedDate() != null) {
            return "Returned from HC";
        }
        if (ar.getRecordSentToHcDate() != null) {
            return "Sent to High Court";
        }
        if (ar.getRecordCompiledDate() != null) {
            return "Record Compiled";
        }
        if (ar.getRecordsRequestedDate() != null) {
            return "Records Requested";
        }
        if (ar.getNoticeOfAppealDate() != null) {
            return "Notice Filed";
        }
        if (ar.getJudgmentDate() != null) {
            return "Judgment Delivered";
        }
        return "Initiated";
    }

    private String stepBadgeStyle(String step) {
        if (step.startsWith("Determined: Allowed")) {
            return "-fx-background-color: #2ecc7122; -fx-text-fill: #2ecc71; -fx-background-radius: 4; -fx-font-weight: bold;";
        }
        if (step.startsWith("Determined: Dismissed")) {
            return "-fx-background-color: #e74c3c22; -fx-text-fill: #e74c3c; -fx-background-radius: 4; -fx-font-weight: bold;";
        }
        if (step.startsWith("Determined")) {
            return "-fx-background-color: #95a5a622; -fx-text-fill: #95a5a6; -fx-background-radius: 4; -fx-font-weight: bold;";
        }
        if (step.contains("Returned")) {
            return "-fx-background-color: #3498db22; -fx-text-fill: #3498db; -fx-background-radius: 4;";
        }
        if (step.contains("Sent")) {
            return "-fx-background-color: #9b59b622; -fx-text-fill: #9b59b6; -fx-background-radius: 4;";
        }
        if (step.contains("Compiled")) {
            return "-fx-background-color: #1abc9c22; -fx-text-fill: #1abc9c; -fx-background-radius: 4;";
        }
        if (step.contains("Requested")) {
            return "-fx-background-color: #f39c1222; -fx-text-fill: #f39c12; -fx-background-radius: 4;";
        }
        if (step.contains("Notice")) {
            return "-fx-background-color: #34495e22; -fx-text-fill: #34495e; -fx-background-radius: 4;";
        }
        return "-fx-background-color: #7f8c8d22; -fx-text-fill: #7f8c8d; -fx-background-radius: 4;";
    }

    private void handleEdit(AppealRecord record) {
        Dialog<AppealRecord> dialog = new Dialog<>();
        dialog.setTitle("Edit Appeal Record - " + record.getCaseNumber());
        DialogHelper.style(dialog);
        dialog.setHeaderText(null);
        dialog.initModality(Modality.APPLICATION_MODAL);
        DialogUtil.applyIcon(dialog);

        VBox content = new VBox(12);
        content.setPadding(new Insets(16, 24, 16, 24));
        content.setPrefWidth(550);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);

        // Define column widths
        ColumnConstraints col1 = new ColumnConstraints(150);
        ColumnConstraints col2 = new ColumnConstraints(300);
        grid.getColumnConstraints().addAll(col1, col2);

        // Fields
        DatePicker dpJudgment = createDatePicker(record.getJudgmentDate());
        DatePicker dpNotice = createDatePicker(record.getNoticeOfAppealDate());
        
        TextField txtAppealCourt = new TextField(record.getAppealCourt());
        TextField txtAppealCaseNum = new TextField(record.getAppealCaseNumber());
        
        DatePicker dpRequested = createDatePicker(record.getRecordsRequestedDate());
        DatePicker dpCompiled = createDatePicker(record.getRecordCompiledDate());
        DatePicker dpSent = createDatePicker(record.getRecordSentToHcDate());
        DatePicker dpReturned = createDatePicker(record.getProceedingsReturnedDate());
        DatePicker dpDetermination = createDatePicker(record.getAppealDeterminationDate());

        ComboBox<String> cbOutcome = new ComboBox<>(FXCollections.observableArrayList("Pending", "Allowed", "Dismissed", "Remitted"));
        cbOutcome.setValue(record.getAppealOutcome() != null ? record.getAppealOutcome() : "Pending");
        cbOutcome.setMaxWidth(Double.MAX_VALUE);

        TextField txtLocation = new TextField(record.getCurrentFileLocation());
        TextArea txtNotes = new TextArea(record.getNotes());
        txtNotes.setPrefRowCount(3);
        txtNotes.setWrapText(true);

        // Add elements to grid
        int row = 0;
        grid.add(new Label("Judgment Date:"), 0, row);
        grid.add(dpJudgment, 1, row++);

        grid.add(new Label("Notice of Appeal Date:"), 0, row);
        grid.add(dpNotice, 1, row++);

        grid.add(new Label("Appeal Court:"), 0, row);
        grid.add(txtAppealCourt, 1, row++);

        grid.add(new Label("High Court Case No:"), 0, row);
        grid.add(txtAppealCaseNum, 1, row++);

        grid.add(new Label("Records Requested Date:"), 0, row);
        grid.add(dpRequested, 1, row++);

        grid.add(new Label("Records Compiled Date:"), 0, row);
        grid.add(dpCompiled, 1, row++);

        grid.add(new Label("Record Sent to HC:"), 0, row);
        grid.add(dpSent, 1, row++);

        grid.add(new Label("Proceedings Returned:"), 0, row);
        grid.add(dpReturned, 1, row++);

        grid.add(new Label("Appeal Determination Date:"), 0, row);
        grid.add(dpDetermination, 1, row++);

        grid.add(new Label("Appeal Outcome:"), 0, row);
        grid.add(cbOutcome, 1, row++);

        grid.add(new Label("Current File Location:"), 0, row);
        grid.add(txtLocation, 1, row++);

        grid.add(new Label("Notes:"), 0, row);
        grid.add(txtNotes, 1, row++);

        content.getChildren().add(grid);
        dialog.getDialogPane().setContent(content);

        ButtonType saveType = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);
        Button saveBtn = (Button) dialog.getDialogPane().lookupButton(saveType);
        saveBtn.setStyle("-fx-background-color: " + tm.accentBlue() + "; -fx-text-fill: white;");

        dialog.setResultConverter(bt -> {
            if (bt == saveType) {
                record.setJudgmentDate(dpJudgment.getValue());
                record.setNoticeOfAppealDate(dpNotice.getValue());
                record.setAppealCourt(txtAppealCourt.getText());
                record.setAppealCaseNumber(txtAppealCaseNum.getText());
                record.setRecordsRequestedDate(dpRequested.getValue());
                record.setRecordCompiledDate(dpCompiled.getValue());
                record.setRecordSentToHcDate(dpSent.getValue());
                record.setProceedingsReturnedDate(dpReturned.getValue());
                record.setAppealDeterminationDate(dpDetermination.getValue());
                record.setAppealOutcome(cbOutcome.getValue());
                record.setCurrentFileLocation(txtLocation.getText());
                record.setNotes(txtNotes.getText());
                return record;
            }
            return null;
        });

        Optional<AppealRecord> res = dialog.showAndWait();
        res.ifPresent(updated -> appealRepo.save(updated, this::refresh));
    }

    private DatePicker createDatePicker(LocalDate value) {
        DatePicker dp = new DatePicker(value);
        dp.setMaxWidth(Double.MAX_VALUE);
        return dp;
    }

    public Parent getRoot() {
        return root;
    }
}
